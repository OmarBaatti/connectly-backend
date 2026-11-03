package com.connectly.user;

import com.connectly.support.IntegrationTestBase;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class PrivacyIntegrationTest extends IntegrationTestBase {

    @Test
    void newUsersAreListedAndShowTheirOnlineStatus() throws Exception {
        User user = createUser(Role.USER);

        call(user, get("/api/users/me/privacy"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.listed").value(true))
                .andExpect(jsonPath("$.showOnline").value(true));
    }

    @Test
    void eachSettingCanBeChangedOnItsOwn() throws Exception {
        User user = createUser(Role.USER);

        call(user, put("/api/users/me/privacy"), "{\"listed\": false}")
                .andExpect(jsonPath("$.listed").value(false))
                .andExpect(jsonPath("$.showOnline").value(true));
        call(user, put("/api/users/me/privacy"), "{\"showOnline\": false}")
                .andExpect(jsonPath("$.listed").value(false))
                .andExpect(jsonPath("$.showOnline").value(false));
        call(user, put("/api/users/me/privacy"), "{}")
                .andExpect(jsonPath("$.listed").value(false));

        User stored = userRepository.findById(user.getId()).orElseThrow();
        assertThat(stored.isListed()).isFalse();
        assertThat(stored.isShowOnline()).isFalse();
    }

    @Test
    void theSettingsBelongToTheCaller() throws Exception {
        User first = createUser(Role.USER);
        User second = createUser(Role.USER);

        call(first, put("/api/users/me/privacy"), "{\"listed\": false}").andExpect(status().isOk());

        call(second, get("/api/users/me/privacy")).andExpect(jsonPath("$.listed").value(true));
    }

    @Test
    void aLoginIsNeeded() throws Exception {
        mvc.perform(get("/api/users/me/privacy")).andExpect(status().isUnauthorized());
    }
}
