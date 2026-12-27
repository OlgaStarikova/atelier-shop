package io.github.olgastarikova.ateliershop.exception;

import io.github.olgastarikova.ateliershop.i18n.Messages;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.servlet.LocaleResolver;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * Turns exceptions into RFC 9457 {@link ProblemDetail} responses.
 * Spring MVC's own errors (malformed JSON, unsupported method, unknown URL...)
 * are handled by {@link ResponseEntityExceptionHandler}.
 *
 * <p>Texts are in the request language, titles stay English. The language is asked from the
 * LocaleResolver, not from LocaleContextHolder: errors of the security filters come before
 * DispatcherServlet has set it.
 */
@Slf4j
@RestControllerAdvice
@RequiredArgsConstructor
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    private static final String FRAMEWORK_KEY = "error.framework.";

    private final Messages messages;
    private final LocaleResolver localeResolver;

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException ex,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request
    ) {
        ProblemDetail problem = ex.getBody();
        problem.setDetail(text(servletRequest(request), ErrorMessage.ERROR_VALIDATION));
        List<Map<String, String>> errors = ex.getBindingResult().getAllErrors().stream()
                .map(error -> Map.of(
                        "field", error instanceof FieldError fieldError
                                ? fieldError.getField()
                                : error.getObjectName(),
                        "message", String.valueOf(error.getDefaultMessage())))
                .toList();
        problem.setProperty("errors", errors);
        return super.handleExceptionInternal(ex, problem, headers, status, request);
    }

    /**
     * Spring's own errors: a general text for the user and Spring's English one in brackets for
     * the developer. In a language without such texts (English too) only Spring's one.
     */
    @Override
    protected ResponseEntity<Object> handleExceptionInternal(
            Exception ex,
            Object body,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request
    ) {
        ResponseEntity<Object> response =
                super.handleExceptionInternal(ex, body, headers, status, request);
        if (response != null && response.getBody() instanceof ProblemDetail problem) {
            Locale locale = localeResolver.resolveLocale(servletRequest(request));
            String general = messages.find(FRAMEWORK_KEY + status.value(), locale);
            if (general == null) {
                general = messages.find(FRAMEWORK_KEY + "other", locale);
            }
            if (general != null) {
                String detail = problem.getDetail();
                problem.setDetail(detail == null ? general : general + " (" + detail + ")");
            }
        }
        return response;
    }

    /** Only photos are uploaded, so the text is about photos; the limit is in the properties. */
    @Override
    protected ResponseEntity<Object> handleMaxUploadSizeExceededException(
            MaxUploadSizeExceededException ex,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request
    ) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                status, text(servletRequest(request), ErrorMessage.IMAGE_TOO_LARGE));
        return super.handleExceptionInternal(ex, problem, headers, status, request);
    }

    /** A broken form or an upload cut in the middle; Spring itself would answer 500. */
    @ExceptionHandler(MultipartException.class)
    public ResponseEntity<Object> handleMultipart(MultipartException ex, WebRequest request) {
        log.warn("Upload not read: {}", ex.toString());
        HttpStatus status = HttpStatus.BAD_REQUEST;
        ProblemDetail problem =
                ProblemDetail.forStatusAndDetail(status, "Failed to read the uploaded form");
        return handleExceptionInternal(ex, problem, new HttpHeaders(), status, request);
    }

    @ExceptionHandler(AppException.class)
    public ProblemDetail handleAppException(AppException ex, HttpServletRequest request) {
        log.debug("Business error {}: {}", ex.getStatus().value(), ex.getMessage());
        return ProblemDetail.forStatusAndDetail(
                ex.getStatus(), text(request, ex.getErrorMessage(), ex.getArgs()));
    }

    /** Failed login: one message for an unknown email and a wrong password. */
    @ExceptionHandler(BadCredentialsException.class)
    public ProblemDetail handleBadCredentials(BadCredentialsException ex,
                                              HttpServletRequest request) {
        return ProblemDetail.forStatusAndDetail(
                HttpStatus.UNAUTHORIZED, text(request, ErrorMessage.AUTH_INVALID_CREDENTIALS));
    }

    /** No token, or an invalid / expired one, on a protected endpoint. */
    @ExceptionHandler(AuthenticationException.class)
    public ProblemDetail handleAuthentication(AuthenticationException ex,
                                              HttpServletRequest request) {
        return ProblemDetail.forStatusAndDetail(
                HttpStatus.UNAUTHORIZED, text(request, ErrorMessage.AUTH_REQUIRED));
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ProblemDetail handleAccessDenied(AccessDeniedException ex, HttpServletRequest request) {
        return ProblemDetail.forStatusAndDetail(
                HttpStatus.FORBIDDEN, text(request, ErrorMessage.AUTH_ACCESS_DENIED));
    }

    @ExceptionHandler(Exception.class)
    public ProblemDetail handleUnexpected(Exception ex, HttpServletRequest request) {
        log.error("Unexpected error", ex);
        return ProblemDetail.forStatusAndDetail(
                HttpStatus.INTERNAL_SERVER_ERROR, text(request, ErrorMessage.ERROR_INTERNAL));
    }

    private String text(HttpServletRequest request, ErrorMessage message, Object... args) {
        return messages.get(message.key(), localeResolver.resolveLocale(request), args);
    }

    private static HttpServletRequest servletRequest(WebRequest request) {
        return ((ServletWebRequest) request).getRequest();
    }
}
