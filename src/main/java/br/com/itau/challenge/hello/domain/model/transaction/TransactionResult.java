package br.com.itau.challenge.hello.domain.model.transaction;

import br.com.itau.challenge.hello.domain.model.account.Account;

public record TransactionResult(Transaction transaction, Account account)
{
}
