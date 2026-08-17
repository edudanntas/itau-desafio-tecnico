package br.com.itau.challenge.hello.adapter.input.web.exception;

import br.com.itau.challenge.hello.domain.exception.AccountNotFoundException;
import br.com.itau.challenge.hello.domain.exception.ConcurrentTransactionsException;
import br.com.itau.challenge.hello.domain.exception.InvalidTransactionException;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import org.junit.jupiter.api.Test;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.BindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.context.request.WebRequest;
import software.amazon.awssdk.core.exception.SdkClientException;

import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.Mockito.mock;

class GlobalExceptionHandlerTest
{
    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void shouldReturnServiceUnavailableWhenCircuitBreakerIsOpen()
    {
        CallNotPermittedException exception = CallNotPermittedException.createCallNotPermittedException(CircuitBreaker.ofDefaults("dynamodb"));

        ErrorResponse response = handler.handleCircuitOpen(exception);

        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, response.getStatusCode());
        assertEquals("10", response.getHeaders().getFirst("Retry-After"));
    }

    @Test
    void shouldReturnServiceUnavailableWhenDynamoDbClientFails()
    {
        SdkClientException exception = SdkClientException.create("connection refused");

        ErrorResponse response = handler.handleCircuitOpen(exception);

        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, response.getStatusCode());
    }

    @Test
    void shouldReturnNotFoundWithTheAccountId()
    {
        UUID accountId = UUID.randomUUID();
        AccountNotFoundException exception = new AccountNotFoundException(accountId);

        ErrorResponse response = handler.handleNotFound(exception);

        assertEquals(HttpStatus.NOT_FOUND, response.getStatusCode());
        assertEquals("Account not found", response.getBody().getTitle());
        assertEquals(accountId, response.getBody().getProperties().get("accountId"));
    }

    @Test
    void shouldReturnBadRequestForAnInvalidTransaction()
    {
        InvalidTransactionException exception = new InvalidTransactionException("amount must be positive");

        ErrorResponse response = handler.handleInvalid(exception);

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertEquals("Invalid transaction", response.getBody().getTitle());
        assertEquals("amount must be positive", response.getBody().getDetail());
    }

    @Test
    void shouldReturnBadRequestForAnIllegalArgument()
    {
        IllegalArgumentException exception = new IllegalArgumentException("bad enum value");

        ErrorResponse response = handler.handleIllegalArgument(exception);

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertEquals("Invalid request", response.getBody().getTitle());
    }

    @Test
    void shouldReturnConflictWithRetryAfterOnConcurrentModification()
    {
        ConcurrentTransactionsException exception = new ConcurrentTransactionsException("conflict");

        ErrorResponse response = handler.handleConflict(exception);

        assertEquals(HttpStatus.CONFLICT, response.getStatusCode());
        assertEquals("1", response.getHeaders().getFirst("Retry-After"));
    }

    @Test
    void shouldReturnInternalServerErrorForAnUnmappedException()
    {
        RuntimeException exception = new RuntimeException("boom");

        ErrorResponse response = handler.handleUnexpected(exception);

        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, response.getStatusCode());
        assertEquals("Internal error", response.getBody().getTitle());
    }

    @Test
    void shouldReturnBadRequestWithFieldErrorsForValidationFailures() throws NoSuchMethodException
    {
        BindingResult bindingResult = new BeanPropertyBindingResult(new Object(), "request");
        bindingResult.addError(new FieldError("request", "type", "type is mandatory"));
        bindingResult.addError(new FieldError("request", "amount", "amount is mandatory"));
        MethodParameter methodParameter = new MethodParameter(getClass().getDeclaredMethod("dummyHandlerMethod", String.class), 0);
        MethodArgumentNotValidException exception = new MethodArgumentNotValidException(methodParameter, bindingResult);

        ResponseEntity<Object> response = handler.handleMethodArgumentNotValid(exception, new HttpHeaders(), HttpStatus.BAD_REQUEST, mock(WebRequest.class));

        assertNotNull(response);
        ProblemDetail body = (ProblemDetail) response.getBody();
        assertEquals("Invalid request", body.getTitle());

        @SuppressWarnings("unchecked")
        Map<String, String> errors = (Map<String, String>) body.getProperties().get("errors");
        assertEquals("type is mandatory", errors.get("type"));
        assertEquals("amount is mandatory", errors.get("amount"));
    }

    private void dummyHandlerMethod(String param)
    {
    }
}
