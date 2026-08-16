package br.com.itau.challenge.hello.domain.exception;

public class InsufficientBalanceException extends TransactionDeclinedException
{
    public InsufficientBalanceException()
    {
        super("INSUFFICIENT_FUNDS", "Insufficient funds");
    }
}
