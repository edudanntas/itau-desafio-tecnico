package br.com.itau.challenge.hello.port.input;

import br.com.itau.challenge.hello.domain.model.transaction.Transaction;
import br.com.itau.challenge.hello.domain.model.transaction.TransactionResult;

public interface ProcessTransactionUseCase
{
    TransactionResult processTransaction(Transaction transaction);
}
