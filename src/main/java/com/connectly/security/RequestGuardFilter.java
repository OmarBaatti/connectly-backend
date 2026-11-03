package com.connectly.security;

import com.connectly.common.AuditLog;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * The first line of defence, before authentication or any parsing:
 * <ul>
 *   <li>a URL with a broken percent-escape (a lone "%", "%zz") or an encoded NUL is refused with
 *       400; left alone, the container's decoder throws and the client would get a 500;</li>
 *   <li>a request body larger than {@value #MAX_BODY_BYTES} bytes is refused with 413 before it is
 *       read, and a body without a declared length (chunked) with 411, so nobody can make the
 *       server buffer an unbounded JSON document. Uploads are exempt: their own limit (5 MB) applies.</li>
 * </ul>
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class RequestGuardFilter extends OncePerRequestFilter {

    static final long MAX_BODY_BYTES = 1024 * 1024;

    private static final Pattern BROKEN_ESCAPE = Pattern.compile("%(?![0-9A-Fa-f]{2})");
    private static final Pattern ENCODED_NUL = Pattern.compile("%00");
    private static final Set<String> METHODS_WITH_BODY = Set.of("POST", "PUT", "PATCH");

    private final RestErrorHandlers errors;

    public RequestGuardFilter(RestErrorHandlers errors) {
        this.errors = errors;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        // /error is the page Spring forwards failed requests to. Reached directly it has nothing to report.
        if ("/error".equals(request.getRequestURI())) {
            errors.write(response, request, HttpStatus.NOT_FOUND, "Resource not found");
            return;
        }
        if (isMalformed(request.getRequestURI()) || isMalformed(request.getQueryString())) {
            reject(request, response, HttpStatus.BAD_REQUEST, "Malformed request URL", "bad-escape");
            return;
        }
        if (METHODS_WITH_BODY.contains(request.getMethod()) && !isMultipart(request)) {
            long length = request.getContentLengthLong();
            if (length > MAX_BODY_BYTES) {
                reject(request, response, HttpStatus.valueOf(413), "Request body is too large (maximum 1 MB)", "body-too-large");
                return;
            }
            if (length < 0 && request.getHeader(HttpHeaders.TRANSFER_ENCODING) != null) {
                reject(request, response, HttpStatus.valueOf(411), "Send a Content-Length header instead of chunked encoding", "no-length");
                return;
            }
        }
        chain.doFilter(request, response);
    }

    private boolean isMalformed(String raw) {
        return raw != null && (BROKEN_ESCAPE.matcher(raw).find() || ENCODED_NUL.matcher(raw).find());
    }

    private boolean isMultipart(HttpServletRequest request) {
        String type = request.getContentType();
        return type != null && type.toLowerCase().startsWith("multipart/");
    }

    private void reject(HttpServletRequest request, HttpServletResponse response, HttpStatus status, String message,
                        String reason) throws IOException {
        AuditLog.warn("REQUEST_REJECTED", "reason", reason, "method", request.getMethod(), "uri", request.getRequestURI());
        errors.write(response, request, status, message);
    }
}
