package br.com.itau.challenge.hello.adapter.input.web.dto;

import java.util.UUID;

public record CreateTransactionRequest(UUID accountId, String type, AmountRequest amount)
{
}