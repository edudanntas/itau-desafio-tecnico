package br.com.itau.challenge.hello.adapter.output.dynamodb;

import br.com.itau.challenge.hello.domain.model.account.Account;
import br.com.itau.challenge.hello.domain.model.account.AccountStatus;
import br.com.itau.challenge.hello.domain.model.account.Money;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.ConditionalCheckFailedException;
import software.amazon.awssdk.services.dynamodb.model.GetItemRequest;
import software.amazon.awssdk.services.dynamodb.model.GetItemResponse;
import software.amazon.awssdk.services.dynamodb.model.PutItemRequest;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Currency;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DynamoDbAccountRepositoryTest
{
    private static final String TABLE_NAME = "Accounts";
    private static final DateTimeFormatter CREATED_AT_FORMATTER = DateTimeFormatter.ofPattern("uuuu-MM-dd'T'HH:mm:ss.SSSSSS'Z'")
            .withZone(ZoneOffset.UTC);

    private final DynamoDbClient dynamoDbClient = mock(DynamoDbClient.class);
    private final DynamoDbAccountRepository repository = new DynamoDbAccountRepository(dynamoDbClient, TABLE_NAME);

    @Test
    void shouldSaveAccountWithConditionExpressionPreventingDuplicates()
    {
        UUID accountId = UUID.randomUUID();
        UUID ownerId = UUID.randomUUID();
        Instant createdAt = Instant.parse("2026-08-16T10:00:00.123456Z");
        Account account = new Account(accountId, Money.zero(Currency.getInstance("BRL")), createdAt, ownerId, AccountStatus.ENABLED);

        repository.saveAccount(account);

        ArgumentCaptor<PutItemRequest> captor = ArgumentCaptor.forClass(PutItemRequest.class);

        verify(dynamoDbClient).putItem(captor.capture());

        PutItemRequest request = captor.getValue();
        Map<String, AttributeValue> item = request.item();

        assertEquals(TABLE_NAME, request.tableName());
        assertEquals("attribute_not_exists(account_id)", request.conditionExpression());
        assertEquals(accountId.toString(), item.get("account_id").s());
        assertEquals(ownerId.toString(), item.get("owner_id").s());
        assertEquals(CREATED_AT_FORMATTER.format(createdAt), item.get("created_at").s());
        assertEquals("ENABLED", item.get("status").s());
        assertEquals("0", item.get("balance").m().get("amount").n());
        assertEquals("BRL", item.get("balance").m().get("currency").s());
    }

    @Test
    void shouldNotThrowWhenAccountAlreadyExists()
    {
        Account account = new Account(UUID.randomUUID(), Money.zero(Currency.getInstance("BRL")), Instant.now(), UUID.randomUUID(), AccountStatus.ENABLED);

        when(dynamoDbClient.putItem(any(PutItemRequest.class)))
                .thenThrow(ConditionalCheckFailedException.builder().message("account already exists").build());

        assertDoesNotThrow(() -> repository.saveAccount(account));
    }

    @Test
    void shouldReturnEmptyWhenAccountDoesNotExist()
    {
        when(dynamoDbClient.getItem(any(GetItemRequest.class))).thenReturn(GetItemResponse.builder().build());

        Optional<Account> found = repository.findAccountById(UUID.randomUUID());

        assertTrue(found.isEmpty());
    }

    @Test
    void shouldUseConsistentReadWhenFetchingAnAccount()
    {
        when(dynamoDbClient.getItem(any(GetItemRequest.class))).thenReturn(GetItemResponse.builder().build());

        repository.findAccountById(UUID.randomUUID());

        ArgumentCaptor<GetItemRequest> captor = ArgumentCaptor.forClass(GetItemRequest.class);
        verify(dynamoDbClient).getItem(captor.capture());

        assertEquals(TABLE_NAME, captor.getValue().tableName());
        assertTrue(captor.getValue().consistentRead());
    }

    @Test
    void shouldMapTheDynamoItemBackToAnAccount()
    {
        UUID accountId = UUID.randomUUID();
        UUID ownerId = UUID.randomUUID();
        Instant createdAt = Instant.parse("2026-08-16T10:00:00.123456Z");

        Map<String, AttributeValue> item = Map.of(
                "account_id", AttributeValue.fromS(accountId.toString()),
                "owner_id", AttributeValue.fromS(ownerId.toString()),
                "created_at", AttributeValue.fromS(CREATED_AT_FORMATTER.format(createdAt)),
                "status", AttributeValue.fromS("DISABLED"),
                "balance", AttributeValue.fromM(Map.of(
                        "amount", AttributeValue.fromN("150.50"),
                        "currency", AttributeValue.fromS("BRL")
                ))
        );

        when(dynamoDbClient.getItem(any(GetItemRequest.class))).thenReturn(GetItemResponse.builder().item(item).build());

        Account found = repository.findAccountById(accountId).orElseThrow();

        assertEquals(accountId, found.getAccountId());
        assertEquals(ownerId, found.getOwnerId());
        assertEquals(createdAt, found.getCreatedAt());
        assertEquals(AccountStatus.DISABLED, found.getStatus());
        assertEquals(new Money(new BigDecimal("150.50"), Currency.getInstance("BRL")), found.getBalance());
    }
}