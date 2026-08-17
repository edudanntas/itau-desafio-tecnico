package br.com.itau.challenge.hello.adapter.output.dynamodb;

import br.com.itau.challenge.hello.domain.exception.AccountDisabledException;
import br.com.itau.challenge.hello.domain.exception.AccountNotFoundException;
import br.com.itau.challenge.hello.domain.exception.ConcurrentTransactionsException;
import br.com.itau.challenge.hello.domain.exception.CurrencyMismatchException;
import br.com.itau.challenge.hello.domain.exception.DuplicateTransactionException;
import br.com.itau.challenge.hello.domain.exception.InsufficientBalanceException;
import br.com.itau.challenge.hello.domain.model.account.Money;
import br.com.itau.challenge.hello.domain.model.transaction.Transaction;
import br.com.itau.challenge.hello.domain.model.transaction.TransactionStatus;
import br.com.itau.challenge.hello.domain.model.transaction.TransactionType;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.CancellationReason;
import software.amazon.awssdk.services.dynamodb.model.GetItemRequest;
import software.amazon.awssdk.services.dynamodb.model.GetItemResponse;
import software.amazon.awssdk.services.dynamodb.model.Put;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItemsRequest;
import software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException;
import software.amazon.awssdk.services.dynamodb.model.Update;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Currency;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DynamoDbTransactionRepositoryTest
{
    private static final String ACCOUNT_TABLE = "Accounts";
    private static final String TRANSACTION_TABLE = "Transactions";
    private static final Currency BRL = Currency.getInstance("BRL");

    private final DynamoDbClient dynamoDbClient = mock(DynamoDbClient.class);
    private final DynamoDbTransactionRepository repository = new DynamoDbTransactionRepository(dynamoDbClient, ACCOUNT_TABLE, TRANSACTION_TABLE);

    @Test
    void shouldProcessACreditTransactionAtomically()
    {
        UUID transactionId = UUID.randomUUID();
        UUID accountId = UUID.randomUUID();
        Money amount = new Money(new BigDecimal("150.00"), BRL);
        Transaction transaction = new Transaction(accountId, amount, transactionId, Instant.parse("2026-08-16T10:00:00Z"), TransactionType.CREDIT);

        Transaction result = repository.process(transaction);

        ArgumentCaptor<TransactWriteItemsRequest> captor = ArgumentCaptor.forClass(TransactWriteItemsRequest.class);
        verify(dynamoDbClient).transactWriteItems(captor.capture());

        List<TransactWriteItem> items = captor.getValue().transactItems();
        Put put = items.get(0).put();
        Update update = items.get(1).update();

        assertEquals(TRANSACTION_TABLE, put.tableName());
        assertEquals("attribute_not_exists(transaction_id)", put.conditionExpression());
        assertEquals(transactionId.toString(), put.item().get("transaction_id").s());
        assertEquals("SUCCEEDED", put.item().get("status").s());

        assertEquals(ACCOUNT_TABLE, update.tableName());
        assertEquals(accountId.toString(), update.key().get("account_id").s());
        assertEquals("SET balance.amount = balance.amount + :value", update.updateExpression());
        assertEquals("attribute_exists(account_id) AND #status = :enabled AND balance.currency = :currency", update.conditionExpression());
        assertEquals("150.00", update.expressionAttributeValues().get(":value").n());
        assertEquals("BRL", update.expressionAttributeValues().get(":currency").s());
        assertEquals("ENABLED", update.expressionAttributeValues().get(":enabled").s());

        assertEquals(TransactionStatus.SUCCEEDED, result.getStatus());
    }

    @Test
    void shouldProcessADebitTransactionWithABalanceGuard()
    {
        UUID transactionId = UUID.randomUUID();
        UUID accountId = UUID.randomUUID();
        Money amount = new Money(new BigDecimal("50.00"), BRL);
        Transaction transaction = new Transaction(accountId, amount, transactionId, Instant.parse("2026-08-16T10:00:00Z"), TransactionType.DEBIT);

        repository.process(transaction);

        ArgumentCaptor<TransactWriteItemsRequest> captor = ArgumentCaptor.forClass(TransactWriteItemsRequest.class);
        verify(dynamoDbClient).transactWriteItems(captor.capture());

        Update update = captor.getValue().transactItems().get(1).update();

        assertEquals("SET balance.amount = balance.amount - :value", update.updateExpression());
        assertEquals("attribute_exists(account_id) AND #status = :enabled AND balance.currency = :currency AND balance.amount >= :value",
                update.conditionExpression());
    }

    @Test
    void shouldThrowDuplicateTransactionExceptionWhenTheTransactionAlreadyExists()
    {
        Transaction transaction = aTransaction();
        when(dynamoDbClient.transactWriteItems(any(TransactWriteItemsRequest.class)))
                .thenThrow(cancelledWith(reason("ConditionalCheckFailed", null), reason("None", null)));

        assertThrows(DuplicateTransactionException.class, () -> repository.process(transaction));
    }

    @Test
    void shouldThrowAccountNotFoundExceptionWhenTheAccountItemIsMissing()
    {
        Transaction transaction = aTransaction();
        when(dynamoDbClient.transactWriteItems(any(TransactWriteItemsRequest.class)))
                .thenThrow(cancelledWith(reason("None", null), reason("ConditionalCheckFailed", null)));

        AccountNotFoundException exception = assertThrows(AccountNotFoundException.class, () -> repository.process(transaction));
        assertEquals(transaction.getAccountId(), exception.getAccountId());
    }

    @Test
    void shouldThrowAccountDisabledExceptionWhenTheAccountIsNotEnabled()
    {
        Transaction transaction = aTransaction();
        Map<String, AttributeValue> accountItem = Map.of("status", AttributeValue.fromS("DISABLED"));
        when(dynamoDbClient.transactWriteItems(any(TransactWriteItemsRequest.class)))
                .thenThrow(cancelledWith(reason("None", null), reason("ConditionalCheckFailed", accountItem)));

        assertThrows(AccountDisabledException.class, () -> repository.process(transaction));
    }

    @Test
    void shouldThrowCurrencyMismatchExceptionWhenBalanceCurrencyDiffers()
    {
        Transaction transaction = aTransaction();
        Map<String, AttributeValue> accountItem = Map.of(
                "status", AttributeValue.fromS("ENABLED"),
                "balance", AttributeValue.fromM(Map.of(
                        "amount", AttributeValue.fromN("500.00"),
                        "currency", AttributeValue.fromS("USD")
                ))
        );
        when(dynamoDbClient.transactWriteItems(any(TransactWriteItemsRequest.class)))
                .thenThrow(cancelledWith(reason("None", null), reason("ConditionalCheckFailed", accountItem)));

        assertThrows(CurrencyMismatchException.class, () -> repository.process(transaction));
    }

    @Test
    void shouldThrowInsufficientBalanceExceptionWhenBalanceIsTooLow()
    {
        Transaction transaction = aTransaction();
        Map<String, AttributeValue> accountItem = Map.of(
                "status", AttributeValue.fromS("ENABLED"),
                "balance", AttributeValue.fromM(Map.of(
                        "amount", AttributeValue.fromN("10.00"),
                        "currency", AttributeValue.fromS("BRL")
                ))
        );
        when(dynamoDbClient.transactWriteItems(any(TransactWriteItemsRequest.class)))
                .thenThrow(cancelledWith(reason("None", null), reason("ConditionalCheckFailed", accountItem)));

        assertThrows(InsufficientBalanceException.class, () -> repository.process(transaction));
    }

    @Test
    void shouldThrowConcurrentTransactionsExceptionOnATransactionConflict()
    {
        Transaction transaction = aTransaction();
        when(dynamoDbClient.transactWriteItems(any(TransactWriteItemsRequest.class)))
                .thenThrow(cancelledWith(reason("TransactionConflict", null), reason("None", null)));

        assertThrows(ConcurrentTransactionsException.class, () -> repository.process(transaction));
    }

    @Test
    void shouldReturnEmptyWhenTransactionDoesNotExist()
    {
        when(dynamoDbClient.getItem(any(GetItemRequest.class))).thenReturn(GetItemResponse.builder().build());

        Optional<Transaction> found = repository.fetchTransactionById(UUID.randomUUID());

        assertTrue(found.isEmpty());
    }

    @Test
    void shouldMapTheDynamoItemBackToATransaction()
    {
        UUID transactionId = UUID.randomUUID();
        UUID accountId = UUID.randomUUID();
        Instant timestamp = Instant.parse("2026-08-16T10:00:00.123456Z");

        Map<String, AttributeValue> item = Map.of(
                "transaction_id", AttributeValue.fromS(transactionId.toString()),
                "account_id", AttributeValue.fromS(accountId.toString()),
                "type", AttributeValue.fromS("DEBIT"),
                "amount", AttributeValue.fromM(Map.of(
                        "value", AttributeValue.fromN("75.00"),
                        "currency", AttributeValue.fromS("BRL")
                )),
                "status", AttributeValue.fromS("SUCCEEDED"),
                "timestamp", AttributeValue.fromS(timestamp.toString())
        );
        when(dynamoDbClient.getItem(any(GetItemRequest.class))).thenReturn(GetItemResponse.builder().item(item).build());

        Transaction found = repository.fetchTransactionById(transactionId).orElseThrow();

        assertEquals(transactionId, found.getId());
        assertEquals(accountId, found.getAccountId());
        assertEquals(TransactionType.DEBIT, found.getType());
        assertEquals(TransactionStatus.SUCCEEDED, found.getStatus());
        assertEquals(timestamp, found.getTimestamp());
        assertEquals(new Money(new BigDecimal("75.00"), BRL), found.getAmount());
    }

    private static Transaction aTransaction()
    {
        return new Transaction(UUID.randomUUID(), new Money(new BigDecimal("150.00"), BRL), UUID.randomUUID(),
                Instant.parse("2026-08-16T10:00:00Z"), TransactionType.CREDIT);
    }

    private static CancellationReason reason(String code, Map<String, AttributeValue> item)
    {
        CancellationReason.Builder builder = CancellationReason.builder().code(code);
        if (item != null) {
            builder.item(item);
        }
        return builder.build();
    }

    private static TransactionCanceledException cancelledWith(CancellationReason... reasons)
    {
        return (TransactionCanceledException) TransactionCanceledException.builder()
                .message("Transaction cancelled")
                .cancellationReasons(reasons)
                .build();
    }
}