
package com.finguard.enterprise.api;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;
import org.springframework.web.server.ResponseStatusException;

import com.finguard.enterprise.syntheticdataset
    .SyntheticDatasetPopulationService.DatasetAlreadyExistsException;

import com.finguard.enterprise.transactionmanagement
    .TransactionManagementService.TransactionValidationException;

import com.finguard.enterprise.transactionmanagement
    .TransactionSearchService.InvalidSearchException;

@RestControllerAdvice
public class ApiExceptionHandler {

    private static final Logger log =
        LoggerFactory.getLogger(ApiExceptionHandler.class);

    public record ApiError(
        String code,
        String message,
        Map<String, String> fieldErrors,
        String requestId,
        Instant timestamp
    ) {}

    private ResponseEntity<ApiError> respond(
            HttpStatus status,
            String code,
            String message,
            Map<String, String> fields) {

        String requestId = UUID.randomUUID().toString();

        return ResponseEntity.status(status)
            .header("X-Request-Id", requestId)
            .body(new ApiError(
                code,
                message,
                fields,
                requestId,
                Instant.now()
            ));
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ApiError> accessDenied(
            AccessDeniedException ex) {

        // Never expose internal permission details.
        return respond(
            HttpStatus.FORBIDDEN,
            "FORBIDDEN",
            "Access denied",
            Map.of()
        );
    }

    @ExceptionHandler(DatasetAlreadyExistsException.class)
    public ResponseEntity<ApiError> datasetConflict(
            DatasetAlreadyExistsException ex) {

        return respond(
            HttpStatus.CONFLICT,
            "DATASET_ALREADY_EXISTS",
            "Dataset overlaps existing synthetic transactions",
            Map.of()
        );
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiError> validation(
            MethodArgumentNotValidException ex) {

        Map<String, String> fields = new LinkedHashMap<>();

        ex.getBindingResult().getFieldErrors().forEach(error ->
            fields.putIfAbsent(
                error.getField(),
                error.getDefaultMessage() == null
                    ? "Invalid value"
                    : error.getDefaultMessage()
            )
        );

        return respond(
            HttpStatus.BAD_REQUEST,
            "VALIDATION_ERROR",
            "Invalid input",
            fields
        );
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiError> invalidJson(
            HttpMessageNotReadableException ex) {

        return respond(
            HttpStatus.BAD_REQUEST,
            "INVALID_REQUEST",
            "Invalid request body",
            Map.of()
        );
    }

    @ExceptionHandler({
        NoResourceFoundException.class,
        NoHandlerFoundException.class
    })
    public ResponseEntity<ApiError> notFound(Exception ex) {

        return respond(
            HttpStatus.NOT_FOUND,
            "NOT_FOUND",
            "Resource not found",
            Map.of()
        );
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ApiError> wrongMethod(
            HttpRequestMethodNotSupportedException ex) {

        return respond(
            HttpStatus.METHOD_NOT_ALLOWED,
            "METHOD_NOT_ALLOWED",
            "HTTP method not supported",
            Map.of()
        );
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<ApiError> expectedError(
            ResponseStatusException ex) {

        HttpStatus status =
            HttpStatus.resolve(ex.getStatusCode().value());

        if (status == null || !status.is4xxClientError()) {
            return unexpected(ex);
        }

        String code = switch (status) {
            case BAD_REQUEST -> "INVALID_REQUEST";
            case UNAUTHORIZED -> "UNAUTHORIZED";
            case FORBIDDEN -> "FORBIDDEN";
            case NOT_FOUND -> "NOT_FOUND";
            case CONFLICT -> "CONFLICT";
            default -> "REQUEST_REJECTED";
        };

        return respond(
            status,
            code,
            "Request cannot be completed",
            Map.of()
        );
    }

    @ExceptionHandler(TransactionValidationException.class)
    public ResponseEntity<ApiError> transactionValidation(
            TransactionValidationException ex) {

        return respond(
            HttpStatus.BAD_REQUEST,
            "VALIDATION_ERROR",
            "Invalid transaction input",
            ex.getFieldErrors()
        );
    }

    @ExceptionHandler(InvalidSearchException.class)
    public ResponseEntity<ApiError> invalidTransactionSearch(
            InvalidSearchException ex) {

        return respond(
            HttpStatus.BAD_REQUEST,
            "VALIDATION_ERROR",
            "Invalid transaction search criteria",
            ex.getFieldErrors()
        );
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiError> unexpected(Exception ex) {

        String requestId = UUID.randomUUID().toString();

        log.error(
            "Unexpected API error. Request ID: {}",
            requestId,
            ex
        );

        return ResponseEntity
            .status(HttpStatus.INTERNAL_SERVER_ERROR)
            .header("X-Request-Id", requestId)
            .body(new ApiError(
                "INTERNAL_ERROR",
                "An unexpected error occurred",
                Map.of(),
                requestId,
                Instant.now()
            ));
    }
}
