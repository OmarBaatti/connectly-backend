package com.connectly.moderation;

import com.connectly.chat.ChatRoom;
import com.connectly.chat.ChatRoomRepository;
import com.connectly.chat.GlobalChatRoom;
import com.connectly.support.IntegrationTestBase;
import com.connectly.user.Role;
import com.connectly.user.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.ResultActions;

import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ReportIntegrationTest extends IntegrationTestBase {

    @Autowired
    ChatRoomRepository roomRepository;
    @Autowired
    MessageReportRepository reportRepository;

    User author, reporter, other;
    ChatRoom room;
    String messageUrl;

    @BeforeEach
    void setUp() throws Exception {
        author = createUser(Role.USER);
        reporter = createUser(Role.USER);
        other = createUser(Role.USER);
        room = roomRepository.save(new GlobalChatRoom("Report test room"));
        String id = read(call(author, post("/api/rooms/" + room.getId() + "/messages"), "{\"content\":\"rude words\"}"), "$.id");
        messageUrl = "/api/rooms/" + room.getId() + "/messages/" + id;
    }

    @Test
    void aRoomMessageCanBeReportedOnceWhileTheReportIsOpen() throws Exception {
        report(reporter, messageUrl, "insulting")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("OPEN"))
                .andExpect(jsonPath("$.reason").value("insulting"))
                .andExpect(jsonPath("$.messageId").isNumber());

        report(reporter, messageUrl, "again").andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("You already reported this message"));
        // Someone else can report the same message.
        report(other, messageUrl, "also rude").andExpect(status().isCreated());
        // And once the first report is closed, the same person can report again.
        MessageReport first = reportRepository.findAll().stream()
                .filter(r -> r.getReporter().getId().equals(reporter.getId())).findFirst().orElseThrow();
        first.setStatus(ReportStatus.DISMISSED);
        reportRepository.saveAndFlush(first);
        report(reporter, messageUrl, "still rude").andExpect(status().isCreated());
    }

    @Test
    void reportsAreValidated() throws Exception {
        report(author, messageUrl, "my own message").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("You cannot report your own message"));
        report(reporter, messageUrl, "   ").andExpect(status().isBadRequest());
        report(reporter, messageUrl, "x".repeat(501)).andExpect(status().isBadRequest());
        report(reporter, "/api/rooms/" + room.getId() + "/messages/999999999", "gone").andExpect(status().isNotFound());
        mvc.perform(post(messageUrl + "/reports").contentType("application/json").content("{\"reason\":\"x\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void aDeletedMessageCannotBeReported() throws Exception {
        call(author, org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete(messageUrl))
                .andExpect(status().isNoContent());

        report(reporter, messageUrl, "too late").andExpect(status().isNotFound());
    }

    @Test
    void theRecipientOfAPrivateMessageCanReportItButOutsidersAndTheSenderCannot() throws Exception {
        String conversation = read(call(author, post("/api/conversations"), "{\"userId\":" + reporter.getId() + "}"), "$.id");
        String message = read(call(author, post("/api/conversations/" + conversation + "/messages"), "{\"content\":\"threat\"}"), "$.id");
        String url = "/api/conversations/" + conversation + "/messages/" + message;

        report(reporter, url, "threatening me").andExpect(status().isCreated());
        report(author, url, "self").andExpect(status().isBadRequest());
        report(other, url, "not mine").andExpect(status().isNotFound());
    }

    @Test
    void usersSeeTheirOwnReportsNewestFirst() throws Exception {
        String second = read(call(author, post("/api/rooms/" + room.getId() + "/messages"), "{\"content\":\"more rude words\"}"), "$.id");
        report(reporter, messageUrl, "first").andExpect(status().isCreated());
        report(reporter, "/api/rooms/" + room.getId() + "/messages/" + second, "second").andExpect(status().isCreated());
        report(other, messageUrl, "someone else's").andExpect(status().isCreated());

        call(reporter, get("/api/reports/mine"))
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[*].reason").value(contains("second", "first")));
        call(reporter, get("/api/reports/mine").param("size", "1").param("page", "1"))
                .andExpect(jsonPath("$.content[0].reason").value("first"))
                .andExpect(jsonPath("$.totalPages").value(2));
        call(reporter, get("/api/reports/mine").param("size", "0")).andExpect(status().isBadRequest());
    }

    private ResultActions report(User user, String url, String reason) throws Exception {
        return call(user, post(url + "/reports"), "{\"reason\":\"" + reason + "\"}");
    }
}
