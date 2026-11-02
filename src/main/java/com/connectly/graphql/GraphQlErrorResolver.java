package com.connectly.graphql;

import com.connectly.common.ApiException;
import com.connectly.common.TooManyRequestsException;
import graphql.GraphQLError;
import graphql.GraphqlErrorBuilder;
import graphql.schema.DataFetchingEnvironment;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import org.springframework.graphql.execution.DataFetcherExceptionResolverAdapter;
import org.springframework.graphql.execution.ErrorType;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Turns the exceptions the services already throw into GraphQL errors, so a client gets the same
 * meaning as a REST client would get from the status code: an error type plus
 * {@code extensions.status} and {@code extensions.code}. Anything unexpected is left to Spring,
 * which hides the details.
 */
@Component
public class GraphQlErrorResolver extends DataFetcherExceptionResolverAdapter {

    @Override
    protected GraphQLError resolveToSingleError(Throwable ex, DataFetchingEnvironment env) {
        if (ex instanceof ApiException api) {
            Map<String, Object> extensions = extensions(api.getStatus());
            if (api instanceof TooManyRequestsException tooMany && tooMany.getRetryAfterSeconds() > 0) {
                extensions.put("retryAfterSeconds", tooMany.getRetryAfterSeconds());
            }
            return error(env, errorType(api.getStatus()), api.getMessage(), extensions);
        }
        if (ex instanceof ConstraintViolationException violations) {
            Map<String, Object> extensions = extensions(HttpStatus.BAD_REQUEST);
            List<Map<String, String>> details = violations.getConstraintViolations().stream()
                    .map(GraphQlErrorResolver::detail)
                    .toList();
            extensions.put("violations", details);
            return error(env, ErrorType.BAD_REQUEST, "Validation failed", extensions);
        }
        if (ex instanceof AccessDeniedException) {
            return error(env, ErrorType.FORBIDDEN, "You do not have permission to do this", extensions(HttpStatus.FORBIDDEN));
        }
        if (ex instanceof AuthenticationException) {
            return error(env, ErrorType.UNAUTHORIZED, "Authentication required", extensions(HttpStatus.UNAUTHORIZED));
        }
        return null;
    }

    private static Map<String, String> detail(ConstraintViolation<?> violation) {
        String path = violation.getPropertyPath().toString();
        String field = path.contains(".") ? path.substring(path.lastIndexOf('.') + 1) : path;
        return Map.of("field", field, "message", violation.getMessage());
    }

    private static Map<String, Object> extensions(HttpStatus status) {
        Map<String, Object> extensions = new LinkedHashMap<>();
        extensions.put("status", status.value());
        extensions.put("code", status.name());
        return extensions;
    }

    private static GraphQLError error(DataFetchingEnvironment env, ErrorType type, String message, Map<String, Object> extensions) {
        return GraphqlErrorBuilder.newError(env).errorType(type).message(message).extensions(extensions).build();
    }

    /** GraphQL has five standard classes; the finer meaning (409, 429, ...) is in extensions.code. */
    private static ErrorType errorType(HttpStatus status) {
        return switch (status) {
            case UNAUTHORIZED -> ErrorType.UNAUTHORIZED;
            case FORBIDDEN -> ErrorType.FORBIDDEN;
            case NOT_FOUND -> ErrorType.NOT_FOUND;
            default -> status.is4xxClientError() ? ErrorType.BAD_REQUEST : ErrorType.INTERNAL_ERROR;
        };
    }
}
