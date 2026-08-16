package br.com.itau.challenge.hello.domain.exception;

public class DuplicateTransactionException extends RuntimeException
{
    public DuplicateTransactionException(String message)
    {
        super(message);
    }
}
