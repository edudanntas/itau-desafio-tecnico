package br.com.itau.challenge.hello.domain.exception;

public class InvalidAccountException extends RuntimeException
{
    public InvalidAccountException(String message)
    {
        super(message);
    }
}
