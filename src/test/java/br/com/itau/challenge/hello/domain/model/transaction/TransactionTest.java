package br.com.itau.challenge.hello.domain.model.transaction;

import br.com.itau.challenge.hello.domain.model.account.Money;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Currency;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class TransactionTest
{
    private static final Currency BRL = Currency.getInstance("BRL");

    @Test
    void shouldMapFieldsCorrectlyUsingTheFullConstructor()
    {
        Money amount = new Money(new BigDecimal("100.00"), BRL);
        UUID id = UUID.randomUUID();
        UUID accountId = UUID.randomUUID();
        Instant timestamp = Instant.now();

        Transaction transaction = new Transaction(amount, id, accountId, TransactionStatus.SUCCEEDED, timestamp, TransactionType.CREDIT);

        assertEquals(amount, transaction.getAmount());
        assertEquals(id, transaction.getId());
        assertEquals(accountId, transaction.getAccountId());
        assertEquals(TransactionStatus.SUCCEEDED, transaction.getStatus());
        assertEquals(timestamp, transaction.getTimestamp());
        assertEquals(TransactionType.CREDIT, transaction.getType());
    }

    @Test
    void shouldMapFieldsCorrectlyUsingTheRequestConstructor()
    {
        Money amount = new Money(new BigDecimal("100.00"), BRL);
        UUID id = UUID.randomUUID();
        UUID accountId = UUID.randomUUID();
        Instant timestamp = Instant.now();

        Transaction transaction = new Transaction(accountId, amount, id, timestamp, TransactionType.DEBIT);

        assertEquals(amount, transaction.getAmount());
        assertEquals(id, transaction.getId());
        assertEquals(accountId, transaction.getAccountId());
        assertEquals(timestamp, transaction.getTimestamp());
        assertEquals(TransactionType.DEBIT, transaction.getType());
        assertNull(transaction.getStatus());
    }

    @Test
    void shouldReturnANewInstanceWithTheGivenStatusWithoutMutatingTheOriginal()
    {
        Transaction original = new Transaction(UUID.randomUUID(), new Money(new BigDecimal("100.00"), BRL), UUID.randomUUID(), Instant.now(), TransactionType.CREDIT);

        Transaction withStatus = original.withStatus(TransactionStatus.SUCCEEDED);

        assertNull(original.getStatus());
        assertEquals(TransactionStatus.SUCCEEDED, withStatus.getStatus());
        assertEquals(original.getId(), withStatus.getId());
        assertEquals(original.getAccountId(), withStatus.getAccountId());
        assertEquals(original.getAmount(), withStatus.getAmount());
        assertEquals(original.getTimestamp(), withStatus.getTimestamp());
        assertEquals(original.getType(), withStatus.getType());
    }
}
