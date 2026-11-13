package co.istad.dara.customer_service.domain.exception;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Builder;

import java.time.Instant;
import java.util.Map;

@Builder
@JsonInclude(JsonInclude.Include.NON_NULL) // Omit null fields like validationErrors when not needed
public record ApiErrorResponse(
        int status,
        String error,
        String message,
        String path,
        String traceId,
        Instant timestamp,
        Map<String, String> validationErrors
) {}