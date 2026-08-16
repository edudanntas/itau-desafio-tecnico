package br.com.itau.challenge.hello.domain.model.transaction;

import br.com.itau.challenge.hello.domain.model.account.Money;

import java.time.Instant;
import java.util.UUID;

public class Transaction
{
    private UUID id;
    private UUID accountId;
    private TransactionType type;
    private Money amount;
    private TransactionStatus status;
    private Instant timestamp;

    public Transaction(Money amount, UUID id, UUID accountId, TransactionStatus status, Instant timestamp, TransactionType type)
    {
        this.amount = amount;
        this.id = id;
        this.accountId = accountId;
        this.status = status;
        this.timestamp = timestamp;
        this.type = type;
    }

    public Transaction()
    {
    }

    public Transaction(UUID accountId, Money amount, UUID id, Instant timestamp, TransactionType type)
    {
        this.accountId = accountId;
        this.amount = amount;
        this.id = id;
        this.timestamp = timestamp;
        this.type = type;
    }

    public Transaction withStatus(TransactionStatus status)
    {
        return new Transaction(this.amount, this.id, this.accountId, status, this.timestamp, this.type);
    }

    public Money getAmount()
    {
        return amount;
    }

    public UUID getId()
    {
        return id;
    }

    public void setId(UUID id)
    {
        this.id = id;
    }

    public TransactionStatus getStatus()
    {
        return status;
    }

    public void setStatus(TransactionStatus status)
    {
        this.status = status;
    }

    public Instant getTimestamp()
    {
        return timestamp;
    }

    public void setTimestamp(Instant timestamp)
    {
        this.timestamp = timestamp;
    }

    public TransactionType getType()
    {
        return type;
    }

    public void setType(TransactionType type)
    {
        this.type = type;
    }

    public UUID getAccountId()
    {
        return accountId;
    }

    public void setAccountId(UUID accountId)
    {
        this.accountId = accountId;
    }
}
