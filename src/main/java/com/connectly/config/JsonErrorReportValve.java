package com.connectly.config;

import com.connectly.common.ApiError;
import org.apache.catalina.connector.Request;
import org.apache.catalina.connector.Response;
import org.apache.catalina.valves.ErrorReportValve;
import org.springframework.http.HttpStatus;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.io.PrintWriter;

/**
 * Tomcat answers some requests itself, before Spring is involved (an invalid URI, headers that are
 * too large, ...), and its default page is HTML that names the server and its exact version.
 * This valve replaces that page with the same generic JSON error the rest of the API uses, so
 * nothing about the server leaks and clients always get one format.
 */
public class JsonErrorReportValve extends ErrorReportValve {

    private static final JsonMapper MAPPER = JsonMapper.builder().build();

    @Override
    protected void report(Request request, Response response, Throwable throwable) {
        int status = response.getStatus();
        if (status < 400 || response.getContentWritten() > 0 || !response.setErrorReported()) {
            return;
        }
        HttpStatus shown = HttpStatus.resolve(status);
        if (shown == null) {
            shown = status < 500 ? HttpStatus.BAD_REQUEST : HttpStatus.INTERNAL_SERVER_ERROR;
        }
        String message = status < 500 ? "The request could not be processed" : "Unexpected error";
        try {
            response.setContentType("application/json");
            response.setCharacterEncoding("UTF-8");
            PrintWriter writer = response.getReporter();
            if (writer != null) {
                writer.write(MAPPER.writeValueAsString(ApiError.of(shown, message, request.getRequestURI())));
                response.finishResponse();
            }
        } catch (IOException | RuntimeException ignored) {
            // The client is gone or the response is already committed: nothing more to do.
        }
    }
}
