package br.com.itau.challenge.hello.application;

import br.com.itau.challenge.hello.domain.exception.AccountNotFoundException;
import br.com.itau.challenge.hello.domain.exception.ConcurrentTransactionsException;
import br.com.itau.challenge.hello.domain.exception.DuplicateTransactionException;
import br.com.itau.challenge.hello.domain.exception.InvalidTransactionException;
import br.com.itau.challenge.hello.domain.exception.TransactionDeclinedException;
import br.com.itau.challenge.hello.domain.model.account.Account;
import br.com.itau.challenge.hello.domain.model.transaction.Transaction;
import br.com.itau.challenge.hello.domain.model.transaction.TransactionResult;
import br.com.itau.challenge.hello.domain.model.transaction.TransactionStatus;
import br.com.itau.challenge.hello.port.input.ProcessTransactionUseCase;
import br.com.itau.challenge.hello.port.output.AccountRepository;
import br.com.itau.challenge.hello.port.output.TransactionRepository;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.resilience.annotation.Retryable;
import org.springframework.stereotype.Service;

@Service
public class ProcessTransactionService implements ProcessTransactionUseCase
{
    private static final Logger log = LoggerFactory.getLogger(ProcessTransactionService.class);
    private final TransactionRepository transactionRepository;
    private final AccountRepository accountRepository;

    public ProcessTransactionService(TransactionRepository transactionRepository, AccountRepository accountRepository)
    {
        this.transactionRepository = transactionRepository;
        this.accountRepository = accountRepository;
    }

    @CircuitBreaker(name = "dynamodb")
    @Retryable(includes = ConcurrentTransactionsException.class, maxRetries = 2, delay = 50, jitter = 15, multiplier = 2)
    @Override
    public TransactionResult processTransaction(Transaction transaction)
    {
        if (transaction.getAmount().amount().signum() <= 0)
            throw new InvalidTransactionException("transaction amount must be positive");
        if (transaction.getId() == null) throw new InvalidTransactionException("transactionId must not be null");
        if (transaction.getAccountId() == null) throw new InvalidTransactionException("accountId must not be null");
        if (transaction.getType() == null) throw new InvalidTransactionException("type must not be null");

        try {
            Transaction transactionResponse = transactionRepository.process(transaction);
            Account accountResponse = accountRepository.findAccountById(transactionResponse.getAccountId())
                    .orElseThrow(() -> new AccountNotFoundException(transactionResponse.getAccountId()));

            return new TransactionResult(transactionResponse, accountResponse);
        }
        catch (DuplicateTransactionException e) {
            Transaction original = transactionRepository.fetchTransactionById(transaction.getId())
                    .orElseThrow(() -> new IllegalStateException("Duplicate transaction but not found"));

            Account account = accountRepository.findAccountById(original.getAccountId())
                    .orElseThrow(() -> new AccountNotFoundException(transaction.getAccountId()));

            log.info("Transaction {} received again, returning the original result", transaction.getId());
            return new TransactionResult(original, account);
        }
        catch (TransactionDeclinedException e) {
            Transaction failed = transaction.withStatus(TransactionStatus.FAILED);

            Account account = accountRepository.findAccountById(transaction.getAccountId())
                    .orElseThrow(() -> new AccountNotFoundException(transaction.getAccountId()));

            log.info("Transaction {} declined: accountId={}, type={}, reason={}",
                    transaction.getId(),
                    transaction.getAccountId(),
                    transaction.getType(),
                    e.getReason());
            return new TransactionResult(failed, account);
        }
    }
}
