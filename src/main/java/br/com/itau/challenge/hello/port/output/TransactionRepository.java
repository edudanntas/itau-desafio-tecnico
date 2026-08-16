package br.com.itau.challenge.hello.port.output;

import br.com.itau.challenge.hello.domain.model.transaction.Transaction;

import java.util.Optional;
import java.util.UUID;

public interface TransactionRepository
{
    Transaction process(Transaction transaction);

    Optional<Transaction> fetchTransactionById(UUID transactionId);
}
