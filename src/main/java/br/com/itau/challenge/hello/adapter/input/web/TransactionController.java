package br.com.itau.challenge.hello.adapter.input.web;

import br.com.itau.challenge.hello.adapter.input.web.dto.CreateTransactionRequest;
import br.com.itau.challenge.hello.adapter.input.web.dto.CreateTransactionResponse;
import br.com.itau.challenge.hello.domain.model.transaction.Transaction;
import br.com.itau.challenge.hello.domain.model.transaction.TransactionResult;
import br.com.itau.challenge.hello.domain.model.transaction.TransactionType;
import br.com.itau.challenge.hello.port.input.ProcessTransactionUseCase;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.UUID;

@RestController
@RequestMapping("/transactions")
public class TransactionController
{
    private final ProcessTransactionUseCase processTransactionUseCase;

    public TransactionController(ProcessTransactionUseCase processTransactionUseCase)
    {
        this.processTransactionUseCase = processTransactionUseCase;
    }

    @PostMapping("/{transactionId}")
    public ResponseEntity<CreateTransactionResponse> processTransaction(@PathVariable UUID transactionId,
                                                                        @Valid @RequestBody CreateTransactionRequest request)
    {

        Transaction transaction = new Transaction(request.accountId(), request.amount().toDomain(), transactionId, Instant.now(), TransactionType.valueOf(request.type()));

        TransactionResult transactionResult = processTransactionUseCase.processTransaction(transaction);

        CreateTransactionResponse result = CreateTransactionResponse.fromDomain(transactionResult);

        return ResponseEntity.ok(result);
    }
}
