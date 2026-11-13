package co.istad.dara.customer_service.domain.exception;

import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.axonframework.commandhandling.CommandExecutionException;
import org.axonframework.modelling.command.AggregateNotFoundException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    // 1. Handle Axon Aggregate / Command Failures
    @ExceptionHandler(CommandExecutionException.class)
    public ResponseEntity<ApiErrorResponse> handleCommandExecutionException(CommandExecutionException ex, HttpServletRequest request) {

        // A. Aggregate Not Found in Event Store (404)
        if (ex.getCause() instanceof AggregateNotFoundException) {
            return buildResponse(HttpStatus.NOT_FOUND, "The requested resource was not found", request);
        }

        // B. Business rule violation thrown via ResponseStatusException (e.g. 409 Conflict)
        if (ex.getCause() instanceof ResponseStatusException rse) {
            HttpStatus status = HttpStatus.valueOf(rse.getStatusCode().value());
            return buildResponse(status, rse.getReason(), request);
        }

        // C. Generic command domain failure (400 Bad Request)
        log.warn("Command execution failed on {}: {}", request.getRequestURI(), ex.getMessage());
        return buildResponse(HttpStatus.BAD_REQUEST, ex.getMessage(), request);
    }

    // 2. Direct AggregateNotFoundException (if uncaught by CommandExecutionException)
    @ExceptionHandler(AggregateNotFoundException.class)
    public ResponseEntity<ApiErrorResponse> handleAggregateNotFoundException(AggregateNotFoundException ex, HttpServletRequest request) {
        return buildResponse(HttpStatus.NOT_FOUND, "The requested resource was not found", request);
    }

    // 3. Handle Spring's ResponseStatusException
    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<ApiErrorResponse> handleResponseStatusException(ResponseStatusException ex, HttpServletRequest request) {
        HttpStatus status = HttpStatus.valueOf(ex.getStatusCode().value());
        return buildResponse(status, ex.getReason(), request);
    }

    // 4. Handle DTO Validation Failures (@Valid: @NotNull, @NotBlank, etc.)
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiErrorResponse> handleValidationException(MethodArgumentNotValidException ex, HttpServletRequest request) {
        Map<String, String> fieldErrors = new HashMap<>();
        for (FieldError error : ex.getBindingResult().getFieldErrors()) {
            fieldErrors.put(error.getField(), error.getDefaultMessage());
        }

        ApiErrorResponse response = ApiErrorResponse.builder()
                .status(HttpStatus.BAD_REQUEST.value())
                .error(HttpStatus.BAD_REQUEST.getReasonPhrase())
                .message("Validation failed for input fields")
                .path(request.getRequestURI())
                .traceId(getOrCreateTraceId(request))
                .timestamp(Instant.now())
                .validationErrors(fieldErrors)
                .build();

        return new ResponseEntity<>(response, HttpStatus.BAD_REQUEST);
    }

    // 5. Catch-All for Unexpected Failures (500 Internal Server Error)
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiErrorResponse> handleUnexpectedException(Exception ex, HttpServletRequest request) {
        String traceId = getOrCreateTraceId(request);

        // 🚨 Log FULL stack trace with Trace ID for engineers to fix
        log.error("💥 Unhandled system error [traceId={}]: {}", traceId, ex.getMessage(), ex);

        // 🛡️ Do NOT leak internal stack trace to client for security reasons
        return buildResponse(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "An unexpected internal error occurred. Please contact support with trace ID: " + traceId,
                request
        );
    }

    // --- Helper Methods ---
    private ResponseEntity<ApiErrorResponse> buildResponse(HttpStatus status, String message, HttpServletRequest request) {
        ApiErrorResponse response = ApiErrorResponse.builder()
                .status(status.value())
                .error(status.getReasonPhrase())
                .message(message)
                .path(request.getRequestURI())
                .traceId(getOrCreateTraceId(request))
                .timestamp(Instant.now())
                .build();

        return new ResponseEntity<>(response, status);
    }

    private String getOrCreateTraceId(HttpServletRequest request) {
        String traceId = request.getHeader("X-Correlation-ID");
        return (traceId != null && !traceId.isBlank()) ? traceId : UUID.randomUUID().toString();
    }
}