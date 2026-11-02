package com.connectly.moderation;

import com.connectly.chat.ChatRoom;
import com.connectly.chat.ChatRoomRepository;
import com.connectly.chat.GlobalChatRoom;
import com.connectly.chat.Message;
import com.connectly.chat.MessageRepository;
import com.connectly.support.IntegrationTestBase;
import com.connectly.user.Role;
import com.connectly.user.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.ResultActions;

import java.time.Instant;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ReportQueueIntegrationTest extends IntegrationTestBase {

    @Autowired
    ChatRoomRepository roomRepository;
    @Autowired
    MessageReportRepository reportRepository;
    @Autowired
    MessageRepository messageRepository;

    User author, reporterOne, reporterTwo, moderator;
    ChatRoom room;
    String messageUrl;
    Long messageId;

    @BeforeEach
    void setUp() throws Exception {
        author = createUser(Role.USER);
        reporterOne = createUser(Role.USER);
        reporterTwo = createUser(Role.USER);
        moderator = createUser(Role.MODERATOR);
        room = roomRepository.save(new GlobalChatRoom("Report queue room"));
        messageId = Long.valueOf(read(call(author, post("/api/rooms/" + room.getId() + "/messages"),
                "{\"content\":\"nasty words\"}"), "$.id"));
        messageUrl = "/api/rooms/" + room.getId() + "/messages/" + messageId;
    }

    @Test
    void theQueueShowsOpenReportsOldestFirstWithTheReportedMessageAndHowManyReportedIt() throws Exception {
        Message other = messageRepository.saveAndFlush(
                new com.connectly.chat.RoomMessage(author, "another message", room));
        MessageReport older = saveReport(messageRepository.findById(messageId).orElseThrow(), reporterOne, "first", 300);
        MessageReport middle = saveReport(other, reporterOne, "second", 200);
        MessageReport newer = saveReport(messageRepository.findById(messageId).orElseThrow(), reporterTwo, "third", 100);

        call(moderator, get("/api/moderation/reports").param("size", "100"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[?(@.id == " + older.getId() + ")].reason").value(contains("first")))
                .andExpect(jsonPath("$.content[?(@.id == " + older.getId() + ")].message.content").value(contains("nasty words")))
                .andExpect(jsonPath("$.content[?(@.id == " + older.getId() + ")].message.kind").value(contains("ROOM")))
                .andExpect(jsonPath("$.content[?(@.id == " + older.getId() + ")].message.roomId").value(contains(room.getId().intValue())))
                .andExpect(jsonPath("$.content[?(@.id == " + older.getId() + ")].reportsOnMessage").value(contains(2)))
                .andExpect(jsonPath("$.content[?(@.id == " + middle.getId() + ")].reportsOnMessage").value(contains(1)))
                .andExpect(jsonPath("$.content[?(@.id == " + newer.getId() + ")].reporter.id").value(contains(reporterTwo.getId().intValue())));

        // Oldest first: the order of our three reports within the queue.
        String ids = call(moderator, get("/api/moderation/reports").param("size", "100")).andReturn().getResponse().getContentAsString();
        org.assertj.core.api.Assertions.assertThat(ids.indexOf("\"id\":" + older.getId() + ","))
                .isLessThan(ids.indexOf("\"id\":" + middle.getId() + ","));
        org.assertj.core.api.Assertions.assertThat(ids.indexOf("\"id\":" + middle.getId() + ","))
                .isLessThan(ids.indexOf("\"id\":" + newer.getId() + ","));
    }

    @Test
    void resolvingWithDeletionRemovesTheMessageAndClosesTheOtherReportsAboutIt() throws Exception {
        String first = read(report(reporterOne, messageUrl, "bad"), "$.id");
        String second = read(report(reporterTwo, messageUrl, "also bad"), "$.id");

        call(moderator, post("/api/moderation/reports/" + first + "/resolve"), "{\"deleteMessage\":true}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RESOLVED"))
                .andExpect(jsonPath("$.handledBy.id").value(moderator.getId().intValue()))
                .andExpect(jsonPath("$.handledAt").isNotEmpty())
                .andExpect(jsonPath("$.message.deleted").value(true))
                // The text stays visible to the moderator as evidence.
                .andExpect(jsonPath("$.message.content").value("nasty words"));

        call(moderator, get("/api/moderation/reports/" + second)).andExpect(jsonPath("$.status").value("RESOLVED"));
        call(reporterOne, get("/api/rooms/" + room.getId() + "/messages"))
                .andExpect(jsonPath("$.content.length()").value(0));
        call(moderator, post("/api/moderation/reports/" + second + "/resolve")).andExpect(status().isConflict());
    }

    @Test
    void resolvingWithoutDeletionLeavesTheMessageAlone() throws Exception {
        String id = read(report(reporterOne, messageUrl, "meh"), "$.id");

        call(moderator, post("/api/moderation/reports/" + id + "/resolve"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RESOLVED"))
                .andExpect(jsonPath("$.message.deleted").value(false));

        call(reporterOne, get("/api/rooms/" + room.getId() + "/messages"))
                .andExpect(jsonPath("$.content[0].content").value("nasty words"));
    }

    @Test
    void dismissingClosesOnlyThatReport() throws Exception {
        String first = read(report(reporterOne, messageUrl, "bad"), "$.id");
        String second = read(report(reporterTwo, messageUrl, "bad too"), "$.id");

        call(moderator, post("/api/moderation/reports/" + first + "/dismiss"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DISMISSED"));

        call(moderator, get("/api/moderation/reports/" + second)).andExpect(jsonPath("$.status").value("OPEN"));
        call(moderator, post("/api/moderation/reports/" + first + "/dismiss")).andExpect(status().isConflict());
        call(moderator, post("/api/moderation/reports/" + first + "/resolve")).andExpect(status().isConflict());
        call(moderator, post("/api/moderation/reports/999999999/dismiss")).andExpect(status().isNotFound());
    }

    @Test
    void closedReportsAreListedByStatusNewestHandledFirst() throws Exception {
        String first = read(report(reporterOne, messageUrl, "one"), "$.id");
        String otherMessage = read(call(author, post("/api/rooms/" + room.getId() + "/messages"), "{\"content\":\"second one\"}"), "$.id");
        String second = read(report(reporterOne, "/api/rooms/" + room.getId() + "/messages/" + otherMessage, "two"), "$.id");
        call(moderator, post("/api/moderation/reports/" + first + "/dismiss")).andExpect(status().isOk());
        call(moderator, post("/api/moderation/reports/" + second + "/dismiss")).andExpect(status().isOk());

        call(moderator, get("/api/moderation/reports").param("status", "DISMISSED"))
                .andExpect(jsonPath("$.content[0].id").value(Integer.parseInt(second)))
                .andExpect(jsonPath("$.content[1].id").value(Integer.parseInt(first)));
        call(moderator, get("/api/moderation/reports").param("status", "OPEN"))
                .andExpect(jsonPath("$.content[*].id").value(not(hasItem(Integer.parseInt(first)))));
        call(moderator, get("/api/moderation/reports").param("status", "NOPE")).andExpect(status().isBadRequest());
        call(moderator, get("/api/moderation/reports").param("size", "0")).andExpect(status().isBadRequest());
    }

    @Test
    void reportedPrivateMessagesAreReadableByModeratorsOnlyThroughTheReport() throws Exception {
        String conversation = read(call(author, post("/api/conversations"), "{\"userId\":" + reporterOne.getId() + "}"), "$.id");
        String dm = read(call(author, post("/api/conversations/" + conversation + "/messages"), "{\"content\":\"private threat\"}"), "$.id");
        // Without a report a moderator cannot see the conversation at all.
        call(moderator, get("/api/conversations/" + conversation + "/messages")).andExpect(status().isNotFound());

        String id = read(call(reporterOne, post("/api/conversations/" + conversation + "/messages/" + dm + "/reports"),
                "{\"reason\":\"threat\"}"), "$.id");

        call(moderator, get("/api/moderation/reports/" + id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message.kind").value("DIRECT"))
                .andExpect(jsonPath("$.message.conversationId").value(Integer.parseInt(conversation)))
                .andExpect(jsonPath("$.message.roomId").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.message.content").value(containsString("private threat")));
        call(moderator, post("/api/moderation/reports/" + id + "/resolve"), "{\"deleteMessage\":true}").andExpect(status().isOk());
        call(reporterOne, get("/api/conversations/" + conversation + "/messages"))
                .andExpect(jsonPath("$.content.length()").value(0));
    }

    private ResultActions report(User reporter, String url, String reason) throws Exception {
        return call(reporter, post(url + "/reports"), "{\"reason\":\"" + reason + "\"}");
    }

    private MessageReport saveReport(Message message, User reporter, String reason, int secondsAgo) {
        MessageReport report = new MessageReport(message, reporter, reason);
        report.setCreatedAt(Instant.now().minusSeconds(secondsAgo));
        return reportRepository.saveAndFlush(report);
    }
}
