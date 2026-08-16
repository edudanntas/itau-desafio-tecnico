package br.com.itau.challenge.hello.adapter.input.web.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.UUID;

public record CreateTransactionRequest(
        @JsonProperty("account_id")
        UUID accountId,
        String type,
        AmountRequest amount)
{
}