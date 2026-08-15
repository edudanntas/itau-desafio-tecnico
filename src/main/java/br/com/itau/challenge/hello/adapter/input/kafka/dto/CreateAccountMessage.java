package br.com.itau.challenge.hello.adapter.input.kafka.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.UUID;

public record CreateAccountMessage(
        UUID id,
        UUID owner,
        @JsonProperty("created_at")
        Long createdAt,
        String status)
{
}
