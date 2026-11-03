package com.connectly.common;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartException;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Exception shielding: whatever goes wrong inside, the client sees a short, generic message in the
 * standard shape, never an exception class name, SQL, a file path or a stack trace.
 */
class GlobalExceptionHandlerTest {

    @RestController
    static class Boom {
        @GetMapping("/boom/{kind}")
        String boom(@PathVariable String kind) {
            return switch (kind) {
                case "api" -> throw new ConflictException("Email already registered");
                case "tooMany" -> throw new TooManyRequestsException("Slow down", 42);
                case "runtime" -> throw new IllegalStateException("secret internal detail: jdbc:postgresql://db:5432/connectly");
                case "sql" -> throw new DataIntegrityViolationException("could not execute statement [ERROR: duplicate key value violates unique constraint \"uk_users_email\"]");
                case "multipart" -> throw new MultipartException("Failed to parse multipart servlet request: org.apache.tomcat.util.http.fileupload.FileUploadException");
                case "denied" -> throw new AccessDeniedException("Access Denied for /etc/passwd");
                case "npe" -> throw new NullPointerException("Cannot invoke \"String.length()\" because \"s\" is null");
                default -> "ok";
            };
        }
    }

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(new Boom()).setControllerAdvice(new GlobalExceptionHandler()).build();
    }

    @Test
    void businessErrorsKeepTheirStatusAndMessage() throws Exception {
        mvc.perform(get("/boom/api"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.error").value("Conflict"))
                .andExpect(jsonPath("$.message").value("Email already registered"))
                .andExpect(jsonPath("$.path").value("/boom/api"))
                .andExpect(jsonPath("$.timestamp").isNotEmpty());
        mvc.perform(get("/boom/tooMany")).andExpect(status().isTooManyRequests()).andExpect(header().string("Retry-After", "42"));
    }

    @Test
    void unexpectedExceptionsBecomeAGenericFiveHundredWithoutAnyDetail() throws Exception {
        for (String kind : new String[]{"runtime", "npe"}) {
            mvc.perform(get("/boom/" + kind))
                    .andExpect(status().isInternalServerError())
                    .andExpect(jsonPath("$.message").value("Unexpected error"))
                    .andExpect(content().string(not(containsString("jdbc"))))
                    .andExpect(content().string(not(containsString("secret"))))
                    .andExpect(content().string(not(containsString("String.length"))))
                    .andExpect(content().string(not(containsString("Exception"))));
        }
    }

    @Test
    void databaseErrorsDoNotRevealConstraintsOrSql() throws Exception {
        mvc.perform(get("/boom/sql"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("The request conflicts with existing data"))
                .andExpect(content().string(not(containsString("uk_users_email"))))
                .andExpect(content().string(not(containsString("duplicate key"))));
    }

    @Test
    void brokenUploadsAreTheClientsMistakeAndRevealNothingAboutTheLibrary() throws Exception {
        mvc.perform(get("/boom/multipart"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Malformed multipart request"))
                .andExpect(content().string(not(containsString("tomcat"))))
                .andExpect(content().string(not(containsString("FileUpload"))));
    }

    @Test
    void accessDeniedDoesNotEchoTheInternalReason() throws Exception {
        mvc.perform(get("/boom/denied"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("You do not have permission to do this"))
                .andExpect(content().string(not(containsString("passwd"))));
    }

    @Test
    void unknownRoutesAndWrongMethodsUseTheSameShape() throws Exception {
        mvc.perform(get("/nowhere")).andExpect(status().isNotFound()).andExpect(jsonPath("$.status").value(404));
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/boom/ok"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.message").value("HTTP method not supported on this path"));
    }
}
