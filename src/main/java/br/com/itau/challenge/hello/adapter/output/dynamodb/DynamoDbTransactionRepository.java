package br.com.itau.challenge.hello.adapter.output.dynamodb;

import br.com.itau.challenge.hello.domain.exception.AccountDisabledException;
import br.com.itau.challenge.hello.domain.exception.AccountNotFoundException;
import br.com.itau.challenge.hello.domain.exception.ConcurrentTransactionsException;
import br.com.itau.challenge.hello.domain.exception.CurrencyMismatchException;
import br.com.itau.challenge.hello.domain.exception.DuplicateTransactionException;
import br.com.itau.challenge.hello.domain.exception.InsufficientBalanceException;
import br.com.itau.challenge.hello.domain.model.account.AccountStatus;
import br.com.itau.challenge.hello.domain.model.account.Money;
import br.com.itau.challenge.hello.domain.model.transaction.Transaction;
import br.com.itau.challenge.hello.domain.model.transaction.TransactionStatus;
import br.com.itau.challenge.hello.domain.model.transaction.TransactionType;
import br.com.itau.challenge.hello.port.output.TransactionRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.CancellationReason;
import software.amazon.awssdk.services.dynamodb.model.GetItemRequest;
import software.amazon.awssdk.services.dynamodb.model.GetItemResponse;
import software.amazon.awssdk.services.dynamodb.model.Put;
import software.amazon.awssdk.services.dynamodb.model.ReturnValuesOnConditionCheckFailure;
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

@Component
public class DynamoDbTransactionRepository implements TransactionRepository
{
    private static final String TRANSACTION_ID_ATTRIBUTE = "transaction_id";
    private static final String ACCOUNT_ID_ATTRIBUTE = "account_id";
    private static final String TYPE_ATTRIBUTE = "type";
    private static final String AMOUNT_ATTRIBUTE = "amount";
    private static final String BALANCE_ATTRIBUTE = "balance";
    private static final String STATUS_ATTRIBUTE = "status";
    private static final String TIMESTAMP_ATTRIBUTE = "timestamp";
    private static final String VALUE_ATTRIBUTE = "value";
    private static final String CURRENCY_ATTRIBUTE = "currency";

    private final DynamoDbClient dynamoDbClient;
    private final String accountTableName;
    private final String transactionTableName;

    public DynamoDbTransactionRepository(DynamoDbClient dynamoDbClient,
                                         @Value("${dynamodb.account-table-name}") String accountTableName,
                                         @Value("${dynamodb.transaction-table-name}") String transactionTableName)
    {
        this.dynamoDbClient = dynamoDbClient;
        this.accountTableName = accountTableName;
        this.transactionTableName = transactionTableName;
    }

    @Override
    public Transaction process(Transaction transaction)
    {
        String operator = transaction.getType().equals(TransactionType.CREDIT) ? "+" : "-";

        String updateExpression = "SET balance.amount = balance.amount %s :value".formatted(operator);
        String conditionExpression;

        if (transaction.getType().equals(TransactionType.CREDIT)) {
            conditionExpression = "attribute_exists(account_id) AND #status = :enabled AND balance.currency = :currency";
        }
        else {
            conditionExpression = "attribute_exists(account_id) AND #status = :enabled AND balance.currency = :currency AND balance.amount >= :value";
        }

        TransactWriteItemsRequest request = TransactWriteItemsRequest.builder()
                .transactItems(buildWriteItems(transaction, updateExpression, conditionExpression))
                .build();

        try {
            dynamoDbClient.transactWriteItems(request);
            return transaction.withStatus(TransactionStatus.SUCCEEDED);
        }
        catch (TransactionCanceledException e) {
            throw mapToDomainException(e, transaction);
        }
    }

    @Override
    public Optional<Transaction> fetchTransactionById(UUID transactionId)
    {
        GetItemRequest request = GetItemRequest.builder()
                .tableName(transactionTableName)
                .key(Map.of(TRANSACTION_ID_ATTRIBUTE, AttributeValue.fromS(transactionId.toString())))
                .consistentRead(true)
                .build();

        GetItemResponse response = dynamoDbClient.getItem(request);

        if (!response.hasItem()) {
            return Optional.empty();
        }

        return Optional.of(toItem(response.item()));
    }

    private List<TransactWriteItem> buildWriteItems(Transaction transaction,
                                                    String accountUpdateExpression,
                                                    String accountConditionExpression)
    {
        TransactWriteItem transactionOperationRequest = TransactWriteItem.builder()
                .put(Put.builder()
                        .tableName(transactionTableName)
                        .item(toTransactionItem(transaction))
                        .conditionExpression("attribute_not_exists(%s)".formatted(TRANSACTION_ID_ATTRIBUTE))
                        .build())
                .build();

        TransactWriteItem accountOperationRequest = TransactWriteItem.builder()
                .update(Update.builder()
                        .tableName(accountTableName)
                        .key(Map.of(ACCOUNT_ID_ATTRIBUTE, AttributeValue.fromS(transaction.getAccountId().toString())))
                        .updateExpression(accountUpdateExpression)
                        .conditionExpression(accountConditionExpression)
                        .expressionAttributeNames(Map.of("#status", STATUS_ATTRIBUTE))
                        .expressionAttributeValues(Map.of(
                                ":value", AttributeValue.fromN(transaction.getAmount().amount().toPlainString()),
                                ":currency", AttributeValue.fromS(transaction.getAmount().currency().getCurrencyCode()),
                                ":enabled", AttributeValue.fromS(AccountStatus.ENABLED.toString())
                        ))
                        .returnValuesOnConditionCheckFailure(ReturnValuesOnConditionCheckFailure.ALL_OLD)
                        .build())
                .build();

        return List.of(transactionOperationRequest, accountOperationRequest);
    }

    private Map<String, AttributeValue> toTransactionItem(Transaction transaction)
    {
        return Map.of(
                TRANSACTION_ID_ATTRIBUTE, AttributeValue.fromS(transaction.getId().toString()),
                ACCOUNT_ID_ATTRIBUTE, AttributeValue.fromS(transaction.getAccountId().toString()),
                TYPE_ATTRIBUTE, AttributeValue.fromS(transaction.getType().toString()),
                AMOUNT_ATTRIBUTE, AttributeValue.fromM(Map.of(
                        "value", AttributeValue.fromN(transaction.getAmount().amount().toPlainString()),
                        "currency", AttributeValue.fromS(transaction.getAmount().currency().getCurrencyCode())
                )),
                STATUS_ATTRIBUTE, AttributeValue.fromS(TransactionStatus.SUCCEEDED.toString()),
                TIMESTAMP_ATTRIBUTE, AttributeValue.fromS(transaction.getTimestamp().toString())
        );
    }

    private Transaction toItem(Map<String, AttributeValue> item)
    {
        UUID transactionId = UUID.fromString(item.get(TRANSACTION_ID_ATTRIBUTE).s());
        UUID accountId = UUID.fromString(item.get(ACCOUNT_ID_ATTRIBUTE).s());
        TransactionType type = TransactionType.valueOf(item.get(TYPE_ATTRIBUTE).s());
        TransactionStatus status = TransactionStatus.valueOf(item.get(STATUS_ATTRIBUTE).s());
        Instant timestamp = Instant.parse(item.get(TIMESTAMP_ATTRIBUTE).s());
        Money amount = toTransactionMoney(item.get(AMOUNT_ATTRIBUTE));

        return new Transaction(amount, transactionId, accountId, status, timestamp, type);
    }

    private Money toMoney(AttributeValue amountAttribute, String amountKey)
    {
        Map<String, AttributeValue> balanceAmount = amountAttribute.m();
        BigDecimal value = new BigDecimal((balanceAmount.get(amountKey).n()));
        Currency currency = Currency.getInstance(balanceAmount.get(CURRENCY_ATTRIBUTE).s());
        return new Money(value, currency);
    }

    private Money toTransactionMoney(AttributeValue attr)
    {
        return toMoney(attr, VALUE_ATTRIBUTE);
    }

    private Money toBalanceMoney(AttributeValue attr)
    {
        return toMoney(attr, AMOUNT_ATTRIBUTE);
    }

    private RuntimeException mapToDomainException(TransactionCanceledException ex, Transaction transaction)
    {
        List<CancellationReason> reasons = ex.cancellationReasons();

        if (reasons.stream().anyMatch(reason -> "TransactionConflict".equals(reason.code()))) {
            return new ConcurrentTransactionsException("Concurrency conflict");
        }

        if (isConditionalCheckFailed(reasons.get(0))) {
            return new DuplicateTransactionException("Transaction already processed");
        }

        if (isConditionalCheckFailed(reasons.get(1))) {
            return mapAccountConditionFailure(reasons.get(1).item(), transaction);
        }

        return new IllegalStateException("Transaction cancelled for unmapped reason", ex);
    }

    private boolean isConditionalCheckFailed(CancellationReason reason)
    {
        return "ConditionalCheckFailed".equals(reason.code());
    }

    private RuntimeException mapAccountConditionFailure(Map<String, AttributeValue> item, Transaction transaction)
    {
        if (item == null || item.isEmpty()) {
            return new AccountNotFoundException(transaction.getAccountId());
        }

        AttributeValue status = item.get(STATUS_ATTRIBUTE);
        if (status == null || !AccountStatus.ENABLED.name().equals(status.s())) {
            return new AccountDisabledException();
        }

        Money balance = toBalanceMoney(item.get(BALANCE_ATTRIBUTE));
        if (!balance.currency().equals(transaction.getAmount().currency())) {
            return new CurrencyMismatchException();
        }

        if (balance.amount().compareTo(transaction.getAmount().amount()) < 0) {
            return new InsufficientBalanceException();
        }

        return new IllegalStateException("Account condition failed for a unknown reason");
    }
}
