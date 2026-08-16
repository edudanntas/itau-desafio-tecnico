package br.com.itau.challenge.hello.domain.exception;

public class AccountNotFoundException extends RuntimeException
{
    public AccountNotFoundException(String message)
    {
        super(message);
    }
}
