package br.com.itau.challenge.hello.adapter.input.web.dto;

import br.com.itau.challenge.hello.domain.model.transaction.TransactionResult;

public record CreateTransactionResponse(TransactionResponse transaction, AccountResponse account)
{
    public static CreateTransactionResponse fromDomain(TransactionResult result)
    {
        return new CreateTransactionResponse(
                TransactionResponse.fromDomain(result.transaction()),
                AccountResponse.fromDomain(result.account())
        );
    }
}
