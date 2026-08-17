package br.com.itau.challenge.hello.domain.model.account;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Currency;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

class AccountTest
{
    private static final Currency BRL = Currency.getInstance("BRL");

    @Test
    void shouldCreateAnAccountWithZeroBrlBalance()
    {
        UUID accountId = UUID.randomUUID();
        UUID ownerId = UUID.randomUUID();
        Instant createdAt = Instant.now();

        Account account = Account.create(accountId, createdAt, ownerId, AccountStatus.ENABLED);

        assertEquals(accountId, account.getAccountId());
        assertEquals(ownerId, account.getOwnerId());
        assertEquals(createdAt, account.getCreatedAt());
        assertEquals(AccountStatus.ENABLED, account.getStatus());
        assertEquals(Money.zero(BRL), account.getBalance());
    }

    @Test
    void shouldIncreaseBalanceWhenCredited()
    {
        Account account = new Account(UUID.randomUUID(), new Money(new BigDecimal("100.00"), BRL), Instant.now(), UUID.randomUUID(), AccountStatus.ENABLED);

        account.credit(new Money(new BigDecimal("50.00"), BRL));

        assertEquals(new Money(new BigDecimal("150.00"), BRL), account.getBalance());
    }

    @Test
    void shouldDecreaseBalanceWhenDebited()
    {
        Account account = new Account(UUID.randomUUID(), new Money(new BigDecimal("100.00"), BRL), Instant.now(), UUID.randomUUID(), AccountStatus.ENABLED);

        account.debit(new Money(new BigDecimal("30.00"), BRL));

        assertEquals(new Money(new BigDecimal("70.00"), BRL), account.getBalance());
    }
}
