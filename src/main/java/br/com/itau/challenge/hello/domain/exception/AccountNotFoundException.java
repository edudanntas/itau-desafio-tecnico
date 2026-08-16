package br.com.itau.challenge.hello.domain.exception;

import java.util.UUID;

public class AccountNotFoundException extends RuntimeException
{
    private final UUID accountId;

    public AccountNotFoundException(UUID accountId)
    {
        super("Account %s not found".formatted(accountId));
        this.accountId = accountId;
    }

    public UUID getAccountId()
    {
        return accountId;
    }
}
