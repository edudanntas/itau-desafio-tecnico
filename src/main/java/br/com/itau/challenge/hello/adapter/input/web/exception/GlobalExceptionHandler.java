package br.com.itau.challenge.hello.adapter.input.web.exception;

import br.com.itau.challenge.hello.domain.exception.AccountNotFoundException;
import br.com.itau.challenge.hello.domain.exception.ConcurrentTransactionsException;
import br.com.itau.challenge.hello.domain.exception.InvalidTransactionException;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;
import software.amazon.awssdk.core.exception.SdkClientException;

import java.util.Objects;
import java.util.stream.Collectors;

@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler
{
    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler({CallNotPermittedException.class, SdkClientException.class})
    public ErrorResponse handleCircuitOpen(Exception e)
    {
        return ErrorResponse.builder(e, HttpStatus.SERVICE_UNAVAILABLE, "Service is temporary unavailable")
                .header(HttpHeaders.RETRY_AFTER, "10")
                .build();
    }

    @ExceptionHandler(AccountNotFoundException.class)
    public ErrorResponse handleNotFound(AccountNotFoundException e)
    {
        return ErrorResponse.builder(e, HttpStatus.NOT_FOUND, "Account not found")
                .title("Account not found")
                .property("accountId", e.getAccountId())
                .build();
    }

    @ExceptionHandler(InvalidTransactionException.class)
    public ErrorResponse handleInvalid(InvalidTransactionException e)
    {
        return ErrorResponse.builder(e, HttpStatus.BAD_REQUEST, e.getMessage())
                .title("Invalid transaction")
                .build();
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ErrorResponse handleIllegalArgument(IllegalArgumentException e)
    {
        return ErrorResponse.builder(e, HttpStatus.BAD_REQUEST, "Invalid request")
                .title("Invalid request")
                .build();
    }

    @ExceptionHandler(ConcurrentTransactionsException.class)
    public ErrorResponse handleConflict(ConcurrentTransactionsException e)
    {
        return ErrorResponse.builder(e, HttpStatus.CONFLICT, "Concurrency conflict, try again")
                .title("Concurrent modification")
                .header(HttpHeaders.RETRY_AFTER, "1")
                .build();
    }

    @ExceptionHandler(Exception.class)
    public ErrorResponse handleUnexpected(Exception e)
    {
        log.error("Unexpected error while processing request", e);
        return ErrorResponse.builder(e, HttpStatus.INTERNAL_SERVER_ERROR, "Internal Error")
                .title("Internal error")
                .build();
    }

    @Override
    protected @Nullable ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request)
    {
        ProblemDetail problem = ex.getBody();
        problem.setTitle("Invalid request");
        problem.setProperty("errors", ex.getBindingResult().getFieldErrors().stream()
                .collect(Collectors.toMap(
                        FieldError::getField,
                        fieldError -> Objects.requireNonNullElse(fieldError.getDefaultMessage(), "invalid"),
                        (a, b) -> a)));
        return ResponseEntity.status(status).body(problem);
    }
}
