package br.com.itau.challenge.hello.domain.model.account;

import java.time.Instant;
import java.util.Currency;
import java.util.UUID;

public class Account
{
    private UUID accountId;
    private UUID ownerId;
    private Instant createdAt;
    private AccountStatus status;
    private Money balance;

    public Account(UUID accountId, Money balance, Instant createdAt, UUID ownerId, AccountStatus status)
    {
        this.accountId = accountId;
        this.balance = balance;
        this.createdAt = createdAt;
        this.ownerId = ownerId;
        this.status = status;
    }

    public Account()
    {
    }

    public static Account create(UUID accountId, Instant createdAt, UUID ownerId, AccountStatus status)
    {
        return new Account(accountId, Money.zero(Currency.getInstance("BRL")), createdAt, ownerId, status);
    }

    public UUID getAccountId()
    {
        return accountId;
    }

    public void setAccountId(UUID accountId)
    {
        this.accountId = accountId;
    }

    public Money getBalance()
    {
        return balance;
    }

    public Instant getCreatedAt()
    {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt)
    {
        this.createdAt = createdAt;
    }

    public UUID getOwnerId()
    {
        return ownerId;
    }

    public void setOwnerId(UUID ownerId)
    {
        this.ownerId = ownerId;
    }

    public AccountStatus getStatus()
    {
        return status;
    }

    public void setStatus(AccountStatus status)
    {
        this.status = status;
    }

    public void credit(Money amount)
    {
        this.balance = this.balance.add(amount);
    }

    public void debit(Money amount)
    {
        this.balance = this.balance.subtract(amount);
    }
}
