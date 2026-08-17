package br.com.itau.challenge.hello.adapter.output.dynamodb;

import br.com.itau.challenge.hello.domain.exception.AccountDisabledException;
import br.com.itau.challenge.hello.domain.exception.AccountNotFoundException;
import br.com.itau.challenge.hello.domain.exception.ConcurrentTransactionsException;
import br.com.itau.challenge.hello.domain.exception.CurrencyMismatchException;
import br.com.itau.challenge.hello.domain.exception.DuplicateTransactionException;
import br.com.itau.challenge.hello.domain.exception.InsufficientBalanceException;
import br.com.itau.challenge.hello.domain.model.account.Account;
import br.com.itau.challenge.hello.domain.model.account.AccountStatus;
import br.com.itau.challenge.hello.domain.model.account.Money;
import br.com.itau.challenge.hello.domain.model.transaction.Transaction;
import br.com.itau.challenge.hello.domain.model.transaction.TransactionStatus;
import br.com.itau.challenge.hello.domain.model.transaction.TransactionType;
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
import java.util.Currency;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArraySet;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Exercises DynamoDbTransactionRepository against a real, running DynamoDB Local instance
 * (see `make db-up`). Not part of `./gradlew test`/`check` since it needs live
 * infrastructure; run explicitly with `./gradlew integrationTest` or `make integration-test`.
 */
class DynamoDbTransactionRepositoryIntegrationTest
{
    private static final Currency BRL = Currency.getInstance("BRL");

    private final String accountTableName = envOrDefault("ACCOUNT_TABLE_NAME", "Accounts");
    private final String transactionTableName = envOrDefault("TRANSACTION_TABLE_NAME", "Transactions");

    private final DynamoDbClient dynamoDbClient = DynamoDbClient
            .builder()
            .endpointOverride(URI.create(envOrDefault("DYNAMODB_ENDPOINT", "http://localhost:8000")))
            .region(Region.of(envOrDefault("DYNAMODB_REGION", "us-east-1")))
            .credentialsProvider(StaticCredentialsProvider.create(AwsBasicCredentials.create("local", "local")))
            .build();

    private final DynamoDbAccountRepository accountRepository = new DynamoDbAccountRepository(dynamoDbClient, accountTableName);
    private final DynamoDbTransactionRepository transactionRepository = new DynamoDbTransactionRepository(dynamoDbClient, accountTableName, transactionTableName);

    private UUID accountId;
    private final Set<UUID> transactionIdsToCleanUp = new CopyOnWriteArraySet<>();

    private static String envOrDefault(String name, String defaultValue)
    {
        String value = System.getenv(name);
        return value != null ? value : defaultValue;
    }

    @BeforeEach
    void setUp()
    {
        accountId = UUID.randomUUID();
        transactionIdsToCleanUp.clear();
    }

    @AfterEach
    void tearDown()
    {
        dynamoDbClient.deleteItem(DeleteItemRequest.builder()
                .tableName(accountTableName)
                .key(Map.of("account_id", AttributeValue.fromS(accountId.toString())))
                .build());

        transactionIdsToCleanUp.forEach(transactionId -> dynamoDbClient.deleteItem(DeleteItemRequest.builder()
                .tableName(transactionTableName)
                .key(Map.of("transaction_id", AttributeValue.fromS(transactionId.toString())))
                .build()));
    }

    @Test
    void shouldProcessACreditTransactionAndIncreaseTheBalance()
    {
        seedAccount(new BigDecimal("100.00"), BRL, AccountStatus.ENABLED);
        Transaction transaction = aTransaction(new BigDecimal("50.00"), BRL, TransactionType.CREDIT);

        Transaction result = transactionRepository.process(transaction);

        assertEquals(TransactionStatus.SUCCEEDED, result.getStatus());
        assertEquals(new Money(new BigDecimal("150.00"), BRL), currentBalance());
        assertEquals(transaction.getId(), transactionRepository.fetchTransactionById(transaction.getId()).orElseThrow().getId());
    }

    @Test
    void shouldProcessADebitTransactionAndDecreaseTheBalance()
    {
        seedAccount(new BigDecimal("100.00"), BRL, AccountStatus.ENABLED);
        Transaction transaction = aTransaction(new BigDecimal("40.00"), BRL, TransactionType.DEBIT);

        transactionRepository.process(transaction);

        assertEquals(new Money(new BigDecimal("60.00"), BRL), currentBalance());
    }

    @Test
    void shouldThrowDuplicateTransactionExceptionOnRetryAndNotDoubleApplyTheBalance()
    {
        seedAccount(new BigDecimal("100.00"), BRL, AccountStatus.ENABLED);
        Transaction transaction = aTransaction(new BigDecimal("50.00"), BRL, TransactionType.CREDIT);

        transactionRepository.process(transaction);
        assertThrows(DuplicateTransactionException.class, () -> transactionRepository.process(transaction));

        assertEquals(new Money(new BigDecimal("150.00"), BRL), currentBalance());
    }

    @Test
    void shouldThrowInsufficientBalanceExceptionAndLeaveTheBalanceUnchanged()
    {
        seedAccount(new BigDecimal("10.00"), BRL, AccountStatus.ENABLED);
        Transaction transaction = aTransaction(new BigDecimal("50.00"), BRL, TransactionType.DEBIT);

        assertThrows(InsufficientBalanceException.class, () -> transactionRepository.process(transaction));

        assertEquals(new Money(new BigDecimal("10.00"), BRL), currentBalance());
    }

    @Test
    void shouldThrowAccountDisabledExceptionAndLeaveTheBalanceUnchanged()
    {
        seedAccount(new BigDecimal("100.00"), BRL, AccountStatus.DISABLED);
        Transaction transaction = aTransaction(new BigDecimal("10.00"), BRL, TransactionType.CREDIT);

        assertThrows(AccountDisabledException.class, () -> transactionRepository.process(transaction));

        assertEquals(new Money(new BigDecimal("100.00"), BRL), currentBalance());
    }

    @Test
    void shouldThrowCurrencyMismatchExceptionAndLeaveTheBalanceUnchanged()
    {
        seedAccount(new BigDecimal("100.00"), BRL, AccountStatus.ENABLED);
        Transaction transaction = aTransaction(new BigDecimal("10.00"), Currency.getInstance("USD"), TransactionType.CREDIT);

        assertThrows(CurrencyMismatchException.class, () -> transactionRepository.process(transaction));

        assertEquals(new Money(new BigDecimal("100.00"), BRL), currentBalance());
    }

    @Test
    void shouldThrowAccountNotFoundExceptionWhenTheAccountDoesNotExist()
    {
        Transaction transaction = aTransaction(new BigDecimal("10.00"), BRL, TransactionType.CREDIT);

        assertThrows(AccountNotFoundException.class, () -> transactionRepository.process(transaction));
    }

    @Test
    void shouldKeepTheBalanceConsistentUnderConcurrentCredits() throws InterruptedException
    {
        seedAccount(BigDecimal.ZERO, BRL, AccountStatus.ENABLED);

        int concurrentTransactions = 10;
        BigDecimal amountPerTransaction = new BigDecimal("10.00");
        ExecutorService executor = Executors.newFixedThreadPool(concurrentTransactions);

        for (int i = 0; i < concurrentTransactions; i++) {
            executor.submit(() -> processWithRetry(aTransaction(amountPerTransaction, BRL, TransactionType.CREDIT)));
        }

        executor.shutdown();
        executor.awaitTermination(30, TimeUnit.SECONDS);

        BigDecimal expectedTotal = amountPerTransaction.multiply(BigDecimal.valueOf(concurrentTransactions));
        assertEquals(new Money(expectedTotal, BRL), currentBalance());
    }

    private void processWithRetry(Transaction transaction)
    {
        transactionIdsToCleanUp.add(transaction.getId());

        for (int attempt = 0; attempt < 10; attempt++) {
            try {
                transactionRepository.process(transaction);
                return;
            }
            catch (ConcurrentTransactionsException e) {
                // same behavior ProcessTransactionService's @Retryable gives it in production
            }
        }

        throw new IllegalStateException("gave up retrying transaction " + transaction.getId() + " after concurrent conflicts");
    }

    private void seedAccount(BigDecimal balance, Currency currency, AccountStatus status)
    {
        Account account = new Account(accountId, new Money(balance, currency), Instant.now(), UUID.randomUUID(), status);
        accountRepository.saveAccount(account);
    }

    private Transaction aTransaction(BigDecimal amount, Currency currency, TransactionType type)
    {
        UUID transactionId = UUID.randomUUID();
        transactionIdsToCleanUp.add(transactionId);
        return new Transaction(accountId, new Money(amount, currency), transactionId, Instant.now(), type);
    }

    private Money currentBalance()
    {
        return accountRepository.findAccountById(accountId).orElseThrow().getBalance();
    }
}
