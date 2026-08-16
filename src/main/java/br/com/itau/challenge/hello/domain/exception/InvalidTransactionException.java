package br.com.itau.challenge.hello.domain.exception;

public class InvalidTransactionException extends RuntimeException
{
    public InvalidTransactionException(String message)
    {
        super(message);
    }
}
