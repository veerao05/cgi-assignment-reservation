package com.cgi.reservation.exception;

import jakarta.servlet.http.HttpServletRequest;
import java.net.URI;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/**
 * Maps domain/integration exceptions to RFC 7807 {@link ProblemDetail} responses.
 * Spring auto-serializes ProblemDetail as {@code application/problem+json} and uses the
 * embedded status field as the HTTP status — no ResponseEntity wrapping needed.
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    /** Bean Validation failures from @Valid @RequestBody — field-level rules on the DTO. */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ProblemDetail handle(MethodArgumentNotValidException ex, HttpServletRequest request) {
        List<Map<String, String>> fieldErrors = ex.getBindingResult().getFieldErrors().stream()
                .map(err -> Map.of(
                        "field", err.getField(),
                        "message", err.getDefaultMessage() == null ? "invalid" : err.getDefaultMessage()))
                .toList();
        log.warn("Validation failed for {}: {}", request.getRequestURI(), fieldErrors);
        ProblemDetail pd = problem(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED",
                "Request validation failed", request);
        pd.setProperty("errors", fieldErrors);
        return pd;
    }

    /** Malformed body — bad JSON, unknown enum value (e.g. paymentMode="FOO"), bad date format, etc. */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ProblemDetail handle(HttpMessageNotReadableException ex, HttpServletRequest request) {
        log.warn("Malformed request body on {}: {}", request.getRequestURI(), ex.getMessage());
        return problem(HttpStatus.BAD_REQUEST, "MALFORMED_REQUEST",
                "Request body could not be parsed", request);
    }

    @ExceptionHandler(InvalidReservationException.class)
    public ProblemDetail handle(InvalidReservationException ex, HttpServletRequest request) {
        log.warn("Invalid reservation: {}", ex.getMessage());
        return problem(HttpStatus.BAD_REQUEST, "INVALID_RESERVATION", ex.getMessage(), request);
    }

    @ExceptionHandler(InvalidPaymentReferenceException.class)
    public ProblemDetail handle(InvalidPaymentReferenceException ex, HttpServletRequest request) {
        log.warn("Invalid payment reference: {}", ex.getMessage());
        return problem(HttpStatus.BAD_REQUEST, "INVALID_PAYMENT_REFERENCE", ex.getMessage(), request);
    }

    /**
     * Malformed bank-transfer payment event reaching an HTTP path (e.g. the AdminController's
     * publish-event endpoint). The Kafka consumer catches this exception internally on its own
     * flow and routes the bad message to the DLT; this handler is the HTTP-side equivalent so
     * an InvalidPaymentEventException doesn't fall through to the catch-all 500.
     */
    @ExceptionHandler(InvalidPaymentEventException.class)
    public ProblemDetail handle(InvalidPaymentEventException ex, HttpServletRequest request) {
        log.warn("Invalid payment event: {}", ex.getMessage());
        return problem(HttpStatus.BAD_REQUEST, "INVALID_PAYMENT_EVENT", ex.getMessage(), request);
    }

    @ExceptionHandler(CreditCardPaymentRejectedException.class)
    public ProblemDetail handle(CreditCardPaymentRejectedException ex, HttpServletRequest request) {
        log.warn("Credit-card payment rejected: {}", ex.getMessage());
        return problem(HttpStatus.UNPROCESSABLE_CONTENT, "CREDIT_CARD_PAYMENT_REJECTED",
                ex.getMessage(), request);
    }

    @ExceptionHandler(CreditCardPaymentServiceException.class)
    public ProblemDetail handle(CreditCardPaymentServiceException ex, HttpServletRequest request) {
        log.error("Credit-card payment service unavailable: {}", ex.getMessage());
        return problem(HttpStatus.BAD_GATEWAY, "CREDIT_CARD_PAYMENT_SERVICE_UNAVAILABLE",
                "credit-card-payment-service is currently unavailable", request);
    }

    /** Missing static resources (e.g. /favicon.ico requested by browsers) — return a clean 404, no stack trace. */
    @ExceptionHandler(NoResourceFoundException.class)
    public ProblemDetail handle(NoResourceFoundException ex, HttpServletRequest request) {
        return problem(HttpStatus.NOT_FOUND, "NOT_FOUND", "Resource not found", request);
    }

    /** Wrong HTTP method for the route (e.g. GET on a POST-only endpoint) — 405, not the catch-all 500. */
    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ProblemDetail handle(HttpRequestMethodNotSupportedException ex, HttpServletRequest request) {
        log.warn("Method not allowed on {}: {}", request.getRequestURI(), ex.getMessage());
        return problem(HttpStatus.METHOD_NOT_ALLOWED, "METHOD_NOT_ALLOWED", ex.getMessage(), request);
    }

    /** Unsupported request Content-Type (e.g. text/plain where JSON is required) — 415, not 500. */
    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ProblemDetail handle(HttpMediaTypeNotSupportedException ex, HttpServletRequest request) {
        log.warn("Unsupported media type on {}: {}", request.getRequestURI(), ex.getMessage());
        return problem(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "UNSUPPORTED_MEDIA_TYPE", ex.getMessage(), request);
    }

    /** Path-variable / request-param that can't be converted to its declared type — 400, not 500. */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ProblemDetail handle(MethodArgumentTypeMismatchException ex, HttpServletRequest request) {
        log.warn("Type mismatch on {}: parameter '{}'", request.getRequestURI(), ex.getName());
        return problem(HttpStatus.BAD_REQUEST, "TYPE_MISMATCH",
                "Invalid value for parameter '" + ex.getName() + "'", request);
    }

    /** Last-resort handler so unexpected errors never leak a stack trace to the client. */
    @ExceptionHandler(Exception.class)
    public ProblemDetail handle(Exception ex, HttpServletRequest request) {
        log.error("Unhandled exception on {}", request.getRequestURI(), ex);
        return problem(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR",
                "An unexpected error occurred", request);
    }

    private ProblemDetail problem(HttpStatus status, String code, String detail,
                                  HttpServletRequest request) {
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(status, detail);
        pd.setInstance(URI.create(request.getRequestURI()));
        // Extensions: machine-readable error code + occurrence timestamp
        pd.setProperty("code", code);
        pd.setProperty("timestamp", Instant.now());
        return pd;
    }
}
