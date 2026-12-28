package com.example.project_management_backend.common.exception;

import com.example.project_management_backend.common.dto.ApiResponse;
import com.example.project_management_backend.common.filter.RequestLoggingFilter;
import com.fasterxml.jackson.databind.exc.InvalidFormatException;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.sql.SQLException;
import java.sql.SQLNonTransientConnectionException;
import java.sql.SQLTransientConnectionException;
import java.time.Duration;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.hibernate.TransactionException;
import org.hibernate.exception.ConstraintViolationException;
import org.slf4j.MDC;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.validation.FieldError;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;
import org.springframework.web.servlet.resource.NoResourceFoundException;
import org.springframework.web.util.DisconnectedClientHelper;

/** Turns every exception into an {@link ApiResponse} and logs it once. */
@Slf4j
@RestControllerAdvice
public class ApiExceptionHandler extends ResponseEntityExceptionHandler {

    private static final String UNEXPECTED = "Something went wrong. Please try again later.";
    private static final String UNAVAILABLE = "The service is temporarily unavailable. Please try again in a moment.";
    private static final Duration DATABASE_RETRY = Duration.ofSeconds(10);

    @ExceptionHandler(ApiException.class)
    ResponseEntity<ApiResponse<Void>> expected(ApiException e) {
        return rejected(e.getStatus(), e, e.getRetryAfter());
    }

    /** Names every wrong cell. Only their number is logged, the messages contain names of users. */
    @ExceptionHandler(InvalidSheetException.class)
    ResponseEntity<ApiResponse<Void>> invalidSheet(InvalidSheetException e) {
        log.warn("400 {}", e.getMessage());
        return ResponseEntity.badRequest().contentType(MediaType.APPLICATION_JSON).body(
                ApiResponse.error(e.getMessage(), e.getErrors(), MDC.get(RequestLoggingFilter.REQUEST_ID)));
    }

    @ExceptionHandler(AccessDeniedException.class)
    ResponseEntity<ApiResponse<Void>> denied(AccessDeniedException e) {
        return rejected(HttpStatus.FORBIDDEN, e, null);
    }

    /** Two requests racing past the service checks end up here, stopped by a database constraint. */
    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<ApiResponse<Void>> constraint(DataIntegrityViolationException e) {
        // SQLState class 22: the value itself cannot be stored, such as a NUL character or the year 99999999
        if (e.getMostSpecificCause() instanceof SQLException sql && sql.getSQLState() != null
                && sql.getSQLState().startsWith("22")) {
            log.warn("400 value cannot be stored, sqlState={}", sql.getSQLState());
            return respond(HttpStatus.BAD_REQUEST, "A value contains unsupported characters or is out of range");
        }
        // Only the name: the database message contains the submitted values
        log.warn("409 database constraint violated: {}",
                e.getCause() instanceof ConstraintViolationException c ? c.getConstraintName() : "unknown");
        return respond(HttpStatus.CONFLICT, "Request conflicts with existing data");
    }

    /** Deadlock or lock timeout: the database cancelled this request in favour of another one. */
    @ExceptionHandler(ConcurrencyFailureException.class)
    ResponseEntity<ApiResponse<Void>> locked(ConcurrencyFailureException e) {
        log.warn("409 stopped because of a simultaneous change", e);
        return respond(HttpStatus.CONFLICT, "Somebody else changed this at the same moment. Please try again.");
    }

    /** Anything unexpected: full details go to the log, never to the client. */
    @ExceptionHandler(Exception.class)
    ResponseEntity<ApiResponse<Void>> unexpected(Exception e, HttpServletRequest request) {
        Throwable database = findConnectionProblem(e);
        if (database != null) {
            // One line per request: during an outage the same stack trace would flood the log
            log.error("503 database is not reachable: {}", database.getMessage());
            return respond(HttpStatus.SERVICE_UNAVAILABLE, UNAVAILABLE, DATABASE_RETRY);
        }
        // A failed write to a live stream always means that the client has gone, in whatever words
        boolean stream = request.getDispatcherType() == DispatcherType.ASYNC && e instanceof IOException;
        if (stream || DisconnectedClientHelper.isClientDisconnectedException(e)) {
            log.info("Client closed the connection before the answer was sent");
            return null;
        }
        log.error("500 unexpected error", e);
        return respond(HttpStatus.INTERNAL_SERVER_ERROR, UNEXPECTED);
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException e, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        Map<String, String> errors = new LinkedHashMap<>();
        e.getBindingResult().getFieldErrors().forEach(f -> errors.putIfAbsent(f.getField(), f.getDefaultMessage()));
        return handleExceptionInternal(e, invalid(errors), headers, status, request);
    }

    /** Query parameters and path variables, such as size=500. */
    @Override
    protected ResponseEntity<Object> handleHandlerMethodValidationException(
            HandlerMethodValidationException e, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        Map<String, String> errors = new LinkedHashMap<>();
        e.getParameterValidationResults().forEach(p -> p.getResolvableErrors().forEach(error -> errors.putIfAbsent(
                error instanceof FieldError f ? f.getField() : p.getMethodParameter().getParameterName(),
                error.getDefaultMessage())));
        return handleExceptionInternal(e, invalid(errors), headers, status, request);
    }

    /** Names the JSON field with the wrong type. Without a field the JSON itself is broken. */
    @Override
    protected ResponseEntity<Object> handleHttpMessageNotReadable(
            HttpMessageNotReadableException e, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        if (e.getCause() instanceof InvalidFormatException invalid && !invalid.getPath().isEmpty()) {
            String field = invalid.getPath().stream()
                    .map(r -> r.getFieldName() == null ? "[" + r.getIndex() + "]" : r.getFieldName())
                    .collect(Collectors.joining("."));
            Class<?> type = invalid.getTargetType();
            String problem = type != null && type.isEnum()
                    ? "must be one of " + Arrays.toString(type.getEnumConstants()) : "has the wrong format";
            return handleExceptionInternal(e, invalid(Map.of(field, problem)), headers, status, request);
        }
        return super.handleHttpMessageNotReadable(e, headers, status, request);
    }

    @Override
    protected ResponseEntity<Object> handleNoResourceFoundException(
            NoResourceFoundException e, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        return handleExceptionInternal(e, ApiResponse.error("URL not found"), headers, status, request);
    }

    /** Spring's own errors: bad JSON, wrong parameter type, unknown URL, unsupported method and so on. */
    @Override
    protected ResponseEntity<Object> handleExceptionInternal(
            Exception e, Object body, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        if (status.is5xxServerError()) {
            log.error("{} request failed", status.value(), e);
            body = ApiResponse.error(UNEXPECTED);
        } else {
            // Only the type and field names: the message can contain submitted values, such as a password.
            log.warn("{} {} {}", status.value(), e.getClass().getSimpleName(),
                    body instanceof ApiResponse<?> r && r.errors() != null ? r.errors().keySet() : "");
            if (!(body instanceof ApiResponse)) {
                body = ApiResponse.error(detail(e, body));
            }
        }
        HttpHeaders jsonHeaders = new HttpHeaders();
        jsonHeaders.putAll(headers);
        jsonHeaders.setContentType(MediaType.APPLICATION_JSON);
        return super.handleExceptionInternal(e, body, jsonHeaders, status, request);
    }

    private static ApiResponse<Void> invalid(Map<String, String> errors) {
        return ApiResponse.error("Validation failed", errors, MDC.get(RequestLoggingFilter.REQUEST_ID));
    }

    /** @return the cause that says the database is down, restarting or out of connections; otherwise null */
    private static Throwable findConnectionProblem(Throwable e) {
        for (Throwable t = e; t != null; t = t.getCause()) {
            if (t instanceof SQLTransientConnectionException || t instanceof SQLNonTransientConnectionException) {
                return t;
            }
            // The connection broke in the middle of a request: then the rollback fails too, without an SQLState
            if (t instanceof TransactionException && t.getCause() instanceof SQLException sql
                    && sql.getSQLState() == null) {
                return t;
            }
            String state = t instanceof SQLException sql ? sql.getSQLState() : null;
            if (state != null && (state.startsWith("08") || state.startsWith("57P") || state.startsWith("53"))) {
                return t;
            }
        }
        return null;
    }

    private static String detail(Exception e, Object body) {
        ProblemDetail problem = body instanceof ProblemDetail p ? p
                : e instanceof ErrorResponse response ? response.getBody() : null;
        return problem == null || problem.getDetail() == null ? "Invalid request" : problem.getDetail();
    }

    private static ResponseEntity<ApiResponse<Void>> rejected(HttpStatus status, Exception e,
            Duration retryAfter) {
        // Messages can include user input; strip control characters so it cannot forge log lines.
        log.warn("{} {}", status.value(), e.getMessage().replaceAll("\\p{Cntrl}", "_"));
        return respond(status, e.getMessage(), retryAfter);
    }

    private static ResponseEntity<ApiResponse<Void>> respond(HttpStatus status, String message) {
        return respond(status, message, null);
    }

    private static ResponseEntity<ApiResponse<Void>> respond(HttpStatus status, String message, Duration retryAfter) {
        ResponseEntity.BodyBuilder response = ResponseEntity.status(status).contentType(MediaType.APPLICATION_JSON);
        if (retryAfter != null) {
            long seconds = Math.max(1, retryAfter.plusMillis(999).toSeconds());
            response.header(HttpHeaders.RETRY_AFTER, String.valueOf(seconds));
        }
        return response.body(ApiResponse.error(message));
    }
}
