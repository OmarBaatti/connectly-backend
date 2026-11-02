package com.connectly.social;

import com.connectly.user.UserSummary;

import java.time.Instant;

public record FriendResponse(UserSummary user, Instant since) {
}
