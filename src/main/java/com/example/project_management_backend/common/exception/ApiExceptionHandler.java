package com.example.project_management_backend.common.exception;

import com.example.project_management_backend.common.dto.ApiResponse;
import com.example.project_management_backend.common.filter.RequestLoggingFilter;
import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/** Turns every exception into an {@link ApiResponse} and logs it once. */
@Slf4j
@RestControllerAdvice
public class ApiExceptionHandler extends ResponseEntityExceptionHandler {

    private static final String UNEXPECTED = "Something went wrong. Please try again later.";

    @ExceptionHandler(NotFoundException.class)
    ResponseEntity<ApiResponse<Void>> notFound(NotFoundException e) {
        return rejected(HttpStatus.NOT_FOUND, e);
    }

    @ExceptionHandler(ConflictException.class)
    ResponseEntity<ApiResponse<Void>> conflict(ConflictException e) {
        return rejected(HttpStatus.CONFLICT, e);
    }

    @ExceptionHandler(BadRequestException.class)
    ResponseEntity<ApiResponse<Void>> badRequest(BadRequestException e) {
        return rejected(HttpStatus.BAD_REQUEST, e);
    }

    @ExceptionHandler(UnauthorizedException.class)
    ResponseEntity<ApiResponse<Void>> unauthorized(UnauthorizedException e) {
        return rejected(HttpStatus.UNAUTHORIZED, e);
    }

    @ExceptionHandler(AccessDeniedException.class)
    ResponseEntity<ApiResponse<Void>> denied(AccessDeniedException e) {
        return rejected(HttpStatus.FORBIDDEN, e);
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
        log.warn("409 database constraint violated", e);
        return respond(HttpStatus.CONFLICT, "Request conflicts with existing data");
    }

    /** Anything unexpected: full details go to the log, never to the client. */
    @ExceptionHandler(Exception.class)
    ResponseEntity<ApiResponse<Void>> unexpected(Exception e) {
        // The console format has no requestId, so it is part of the message here
        log.error("500 unexpected error, requestId={}", MDC.get(RequestLoggingFilter.REQUEST_ID), e);
        return respond(HttpStatus.INTERNAL_SERVER_ERROR, UNEXPECTED);
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException e, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        Map<String, String> errors = new LinkedHashMap<>();
        e.getBindingResult().getFieldErrors().forEach(f -> errors.putIfAbsent(f.getField(), f.getDefaultMessage()));
        ApiResponse<Void> body =
                ApiResponse.error("Validation failed", errors, MDC.get(RequestLoggingFilter.REQUEST_ID));
        return handleExceptionInternal(e, body, headers, status, request);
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
            log.error("{} request failed, requestId={}", status.value(), MDC.get(RequestLoggingFilter.REQUEST_ID), e);
            body = ApiResponse.error(UNEXPECTED);
        } else {
            // Only the type: the message can contain submitted values, such as a password.
            log.warn("{} {}", status.value(), e.getClass().getSimpleName());
            if (!(body instanceof ApiResponse)) {
                body = ApiResponse.error(detail(e, body));
            }
        }
        HttpHeaders jsonHeaders = new HttpHeaders();
        jsonHeaders.putAll(headers);
        jsonHeaders.setContentType(MediaType.APPLICATION_JSON);
        return super.handleExceptionInternal(e, body, jsonHeaders, status, request);
    }

    private static String detail(Exception e, Object body) {
        ProblemDetail problem = body instanceof ProblemDetail p ? p
                : e instanceof ErrorResponse response ? response.getBody() : null;
        return problem == null || problem.getDetail() == null ? "Invalid request" : problem.getDetail();
    }

    private static ResponseEntity<ApiResponse<Void>> rejected(HttpStatus status, Exception e) {
        // Messages can include user input; strip control characters so it cannot forge log lines.
        log.warn("{} {}", status.value(), e.getMessage().replaceAll("\\p{Cntrl}", "_"));
        return respond(status, e.getMessage());
    }

    private static ResponseEntity<ApiResponse<Void>> respond(HttpStatus status, String message) {
        return ResponseEntity.status(status)
                .contentType(MediaType.APPLICATION_JSON)
                .body(ApiResponse.error(message));
    }
}
