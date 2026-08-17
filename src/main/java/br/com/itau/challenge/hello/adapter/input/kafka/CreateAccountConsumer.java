package br.com.itau.challenge.hello.adapter.input.kafka;

import br.com.itau.challenge.hello.adapter.input.kafka.dto.CreateAccountMessage;
import br.com.itau.challenge.hello.domain.exception.InvalidAccountException;
import br.com.itau.challenge.hello.domain.model.account.Account;
import br.com.itau.challenge.hello.domain.model.account.AccountStatus;
import br.com.itau.challenge.hello.port.input.SaveAccountUseCase;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

@Component
public class CreateAccountConsumer
{
    private final ObjectMapper objectMapper;
    private final SaveAccountUseCase saveAccountUseCase;

    public CreateAccountConsumer(ObjectMapper objectMapper, SaveAccountUseCase saveAccountUseCase)
    {
        this.objectMapper = objectMapper;
        this.saveAccountUseCase = saveAccountUseCase;
    }

    @KafkaListener(topics = "${create-account.topic-name}")
    public void consume(String payload)
    {
        JsonNode accountNode = objectMapper.readTree(payload).get("account");

        if (accountNode == null) {
            throw new InvalidAccountException("account is mandatory");
        }

        CreateAccountMessage message = objectMapper.treeToValue(accountNode, CreateAccountMessage.class);

        if (message.createdAt() == null) {
            throw new InvalidAccountException("created_at is mandatory");
        }

        if (message.status() == null) {
            throw new InvalidAccountException("status is mandatory");
        }

        Instant createdAt = Instant.EPOCH.plus(message.createdAt(), ChronoUnit.MICROS);
        saveAccountUseCase.saveAccount(Account.create(message.id(), createdAt, message.owner(), AccountStatus.valueOf(message.status())));
    }

}
