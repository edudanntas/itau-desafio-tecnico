package br.com.itau.challenge.hello.adapter.output.dynamodb;

import br.com.itau.challenge.hello.domain.model.account.Account;
import br.com.itau.challenge.hello.domain.model.account.AccountStatus;
import br.com.itau.challenge.hello.domain.model.account.Money;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.DeleteItemRequest;

import java.math.BigDecimal;
import java.net.URI;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Currency;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Exercises DynamoDbAccountRepository against a real, running DynamoDB Local instance
 * (see `make db-up`). Not part of `./gradlew test`/`check` since it needs live
 * infrastructure; run explicitly with `./gradlew integrationTest` or `make integration-test`.
 */
class DynamoDbAccountRepositoryIntegrationTest
{
    private final String tableName = envOrDefault("ACCOUNT_TABLE_NAME", "Accounts");

    private final DynamoDbClient dynamoDbClient = DynamoDbClient
            .builder()
            .endpointOverride(URI.create(envOrDefault("DYNAMODB_ENDPOINT", "http://localhost:8000")))
            .region(Region.of(envOrDefault("DYNAMODB_REGION", "us-east-1")))
            .credentialsProvider(StaticCredentialsProvider.create(AwsBasicCredentials.create("local", "local")))
            .build();

    private final DynamoDbAccountRepository repository = new DynamoDbAccountRepository(dynamoDbClient, tableName);

    private UUID accountId;

    private static String envOrDefault(String name, String defaultValue)
    {
        String value = System.getenv(name);
        return value != null ? value : defaultValue;
    }

    @BeforeEach
    void setUp()
    {
        accountId = UUID.randomUUID();
    }

    @AfterEach
    void tearDown()
    {
        dynamoDbClient.deleteItem(DeleteItemRequest.builder()
                .tableName(tableName)
                .key(Map.of("account_id", AttributeValue.fromS(accountId.toString())))
                .build());
    }

    @Test
    void shouldPersistAnAccountThatCanBeReadBackFromTheRealTable()
    {
        UUID ownerId = UUID.randomUUID();
        Instant createdAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
        Account account = new Account(accountId, Money.zero(Currency.getInstance("BRL")), createdAt, ownerId, AccountStatus.ENABLED);

        repository.saveAccount(account);

        Optional<Account> found = repository.findAccountById(accountId);

        assertTrue(found.isPresent());
        assertEquals(accountId, found.get().getAccountId());
        assertEquals(ownerId, found.get().getOwnerId());
        assertEquals(createdAt, found.get().getCreatedAt());
        assertEquals(AccountStatus.ENABLED, found.get().getStatus());
        assertEquals(Money.zero(Currency.getInstance("BRL")), found.get().getBalance());
    }

    @Test
    void shouldReturnEmptyWhenAccountDoesNotExist()
    {
        Optional<Account> found = repository.findAccountById(UUID.randomUUID());

        assertTrue(found.isEmpty());
    }

    @Test
    void shouldIgnoreDuplicateAccountCreationBecauseSaveIsIdempotent()
    {
        UUID ownerId = UUID.randomUUID();
        Instant createdAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
        Account original = new Account(accountId, Money.zero(Currency.getInstance("BRL")), createdAt, ownerId, AccountStatus.ENABLED);
        repository.saveAccount(original);

        Account duplicateWithDifferentData = new Account(accountId, new Money(new BigDecimal("999.00"), Currency.getInstance("BRL")),
                createdAt, UUID.randomUUID(), AccountStatus.DISABLED);
        repository.saveAccount(duplicateWithDifferentData);

        Account found = repository.findAccountById(accountId).orElseThrow();
        assertEquals(ownerId, found.getOwnerId());
        assertEquals(AccountStatus.ENABLED, found.getStatus());
        assertEquals(Money.zero(Currency.getInstance("BRL")), found.getBalance());
    }
}
