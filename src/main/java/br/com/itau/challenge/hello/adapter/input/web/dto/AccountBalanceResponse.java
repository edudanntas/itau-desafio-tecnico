package br.com.itau.challenge.hello.adapter.input.web.dto;

import br.com.itau.challenge.hello.domain.model.account.Money;

import java.math.BigDecimal;

public record AccountBalanceResponse(BigDecimal amount, String currency)
{
    public static AccountBalanceResponse fromDomain(Money money)
    {
        return new AccountBalanceResponse(money.amount(), money.currency().getCurrencyCode());
    }
}
