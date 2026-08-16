package br.com.itau.challenge.hello.domain.exception;

public class ConcurrentTransactionsException extends RuntimeException
{
    public ConcurrentTransactionsException(String message)
    {
        super(message);
    }
}
