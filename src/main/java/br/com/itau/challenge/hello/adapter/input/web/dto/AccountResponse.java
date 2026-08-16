package br.com.itau.challenge.hello.adapter.input.web.dto;

import br.com.itau.challenge.hello.domain.model.account.Account;

import java.util.UUID;

public record AccountResponse(UUID id, AccountBalanceResponse balance)
{
    public static AccountResponse fromDomain(Account account)
    {
        return new AccountResponse(
                account.getAccountId(),
                AccountBalanceResponse.fromDomain(account.getBalance())
        );
    }
}
