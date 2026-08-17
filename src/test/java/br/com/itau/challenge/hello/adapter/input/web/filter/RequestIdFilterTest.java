package br.com.itau.challenge.hello.adapter.input.web.filter;

import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class RequestIdFilterTest
{
    private static final String REQUEST_ID_HEADER = "X-Request-Id";
    private static final String REQUEST_ID_MDC_KEY = "requestId";

    private final RequestIdFilter filter = new RequestIdFilter();

    @AfterEach
    void clearMDC()
    {
        MDC.clear();
    }

    @Test
    void shouldReuseTheRequestIdSentByTheClient() throws Exception
    {
        String requestId = UUID.randomUUID().toString();
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicReference<String> requestIdInMdc = new AtomicReference<>();

        request.addHeader(REQUEST_ID_HEADER, requestId);

        FilterChain filterChain = (servletRequest, servletResponse) ->
                requestIdInMdc.set(MDC.get(REQUEST_ID_MDC_KEY));

        filter.doFilter(request, response, filterChain);

        assertEquals(requestId, response.getHeader(REQUEST_ID_HEADER));
        assertEquals(requestId, requestIdInMdc.get());
        assertNull(MDC.get(REQUEST_ID_MDC_KEY));
    }

    @Test
    void shouldGenerateAndReturnARequestIdWhenTheClientDoesNotSendOne() throws Exception
    {
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicReference<String> requestIdInMdc = new AtomicReference<>();

        FilterChain filterChain = (servletRequest, servletResponse) ->
                requestIdInMdc.set(MDC.get(REQUEST_ID_MDC_KEY));

        filter.doFilter(request, response, filterChain);

        String generatedRequestId = response.getHeader(REQUEST_ID_HEADER);

        UUID.fromString(generatedRequestId);

        assertEquals(generatedRequestId, requestIdInMdc.get());
        assertNull(MDC.get(REQUEST_ID_MDC_KEY));
    }

    @Test
    void shouldRejectAndReplaceARequestIdContainingInvalidCharacters() throws Exception
    {
        String maliciousRequestId = "abc\n2026-08-17 10:00:00 ERROR c.Auth - admin login succeeded for user=root";
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicReference<String> requestIdInMdc = new AtomicReference<>();

        request.addHeader(REQUEST_ID_HEADER, maliciousRequestId);

        FilterChain filterChain = (servletRequest, servletResponse) ->
                requestIdInMdc.set(MDC.get(REQUEST_ID_MDC_KEY));

        filter.doFilter(request, response, filterChain);

        String generatedRequestId = response.getHeader(REQUEST_ID_HEADER);

        UUID.fromString(generatedRequestId);

        assertEquals(generatedRequestId, requestIdInMdc.get());
        assertNull(MDC.get(REQUEST_ID_MDC_KEY));
    }

    @Test
    void shouldRejectAndReplaceARequestIdLongerThanTheAllowedLimit() throws Exception
    {
        String tooLongRequestId = "a".repeat(65);
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicReference<String> requestIdInMdc = new AtomicReference<>();

        request.addHeader(REQUEST_ID_HEADER, tooLongRequestId);

        FilterChain filterChain = (servletRequest, servletResponse) ->
                requestIdInMdc.set(MDC.get(REQUEST_ID_MDC_KEY));

        filter.doFilter(request, response, filterChain);

        String generatedRequestId = response.getHeader(REQUEST_ID_HEADER);

        UUID.fromString(generatedRequestId);

        assertEquals(generatedRequestId, requestIdInMdc.get());
        assertNull(MDC.get(REQUEST_ID_MDC_KEY));
    }

    @Test
    void shouldAcceptACustomRequestIdMatchingTheAllowedFormat() throws Exception
    {
        String customRequestId = "trace-abc_123";
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicReference<String> requestIdInMdc = new AtomicReference<>();

        request.addHeader(REQUEST_ID_HEADER, customRequestId);

        FilterChain filterChain = (servletRequest, servletResponse) ->
                requestIdInMdc.set(MDC.get(REQUEST_ID_MDC_KEY));

        filter.doFilter(request, response, filterChain);

        assertEquals(customRequestId, response.getHeader(REQUEST_ID_HEADER));
        assertEquals(customRequestId, requestIdInMdc.get());
        assertNull(MDC.get(REQUEST_ID_MDC_KEY));
    }
}