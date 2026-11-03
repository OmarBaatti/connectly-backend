package com.connectly.common;

import com.connectly.support.IntegrationTestBase;
import com.connectly.user.Role;
import com.connectly.user.User;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.MediaType;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Security-relevant events leave one clear line each, and secrets never reach the log. */
@ExtendWith(OutputCaptureExtension.class)
class AuditLoggingIntegrationTest extends IntegrationTestBase {

    @Test
    void aFailedLoginIsLoggedWithTheEmailButNeverThePassword(CapturedOutput output) throws Exception {
        User user = createUser(Role.USER);
        String secret = "Wr0ngPasswordSecretXYZ";

        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + user.getEmail() + "\",\"password\":\"" + secret + "\"}"))
                .andExpect(status().isUnauthorized());

        assertThat(output.getAll()).contains("AUDIT LOGIN_FAILED email=" + user.getEmail());
        assertThat(output.getAll()).doesNotContain(secret);
    }

    @Test
    void sanctionsAndRoleChangesNameTheActorAndTheTarget(CapturedOutput output) throws Exception {
        User admin = createUser(Role.ADMIN);
        User target = createUser(Role.USER);

        call(admin, post("/api/moderation/users/" + target.getId() + "/mutes"), "{\"durationMinutes\":15,\"reason\":\"private reason text\"}")
                .andExpect(status().isCreated());
        call(admin, post("/api/moderation/users/" + target.getId() + "/ban")).andExpect(status().isCreated());
        call(admin, patch("/api/admin/users/" + target.getId() + "/role"), "{\"role\":\"MODERATOR\"}").andExpect(status().isOk());

        String log = output.getAll();
        assertThat(log).contains("AUDIT MUTE actor=" + admin.getId() + " target=" + target.getId() + " minutes=15");
        assertThat(log).contains("AUDIT BAN actor=" + admin.getId() + " target=" + target.getId());
        assertThat(log).contains("AUDIT ROLE_CHANGED actor=" + admin.getId() + " target=" + target.getId() + " from=USER to=MODERATOR");
        // Free text written by users or moderators is not copied into the audit trail.
        assertThat(log).doesNotContain("private reason text");
    }

    @Test
    void rejectedRequestsAreLoggedWithoutLettingTheClientForgeLines(CapturedOutput output) throws Exception {
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/rooms")
                        .with(request -> {
                            ((org.springframework.mock.web.MockHttpServletRequest) request).setQueryString("q=%0Aevil%");
                            return request;
                        }))
                .andExpect(status().isBadRequest());

        assertThat(output.getAll()).contains("AUDIT REQUEST_REJECTED reason=bad-escape");
        assertThat(output.getAll().lines().filter(line -> line.contains("evil")).count()).isLessThanOrEqualTo(1);
    }
}
