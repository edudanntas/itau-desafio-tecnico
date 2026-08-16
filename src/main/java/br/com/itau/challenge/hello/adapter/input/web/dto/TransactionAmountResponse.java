package br.com.itau.challenge.hello.adapter.input.web.dto;

import br.com.itau.challenge.hello.domain.model.account.Money;

import java.math.BigDecimal;

public record TransactionAmountResponse(BigDecimal value, String currency)
{
    public static TransactionAmountResponse fromDomain(Money money)
    {
        return new TransactionAmountResponse(money.amount(), money.currency().getCurrencyCode());
    }
}
