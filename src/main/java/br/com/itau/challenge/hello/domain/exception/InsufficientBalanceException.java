package br.com.itau.challenge.hello.domain.exception;

public class InsufficientBalanceException extends RuntimeException
{
    public InsufficientBalanceException(String message)
    {
        super(message);
    }
}
