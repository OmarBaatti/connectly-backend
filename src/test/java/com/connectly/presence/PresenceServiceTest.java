package com.connectly.presence;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;

class PresenceServiceTest {

    /** A clock the test moves by hand. */
    static class MovableClock extends Clock {
        private Instant now = Instant.parse("2026-11-03T12:00:00Z");

        void advance(Duration by) {
            now = now.plus(by);
        }

        @Override
        public java.time.ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }

    @Test
    void nobodyIsOnlineUntilSeen() {
        PresenceService presence = new PresenceService(new MovableClock());

        assertThat(presence.isOnline(1L)).isFalse();
        assertThat(presence.onlineIds()).isEmpty();
    }

    @Test
    void someoneSeenJustNowIsOnline() {
        PresenceService presence = new PresenceService(new MovableClock());

        presence.touch(1L);

        assertThat(presence.isOnline(1L)).isTrue();
        assertThat(presence.onlineIds()).containsExactly(1L);
    }

    @Test
    void theyStayOnlineForTwoMinutesAndThenGoOffline() {
        MovableClock clock = new MovableClock();
        PresenceService presence = new PresenceService(clock);
        presence.touch(1L);

        clock.advance(Duration.ofSeconds(119));
        assertThat(presence.isOnline(1L)).isTrue();

        clock.advance(Duration.ofSeconds(2));
        assertThat(presence.isOnline(1L)).isFalse();
        assertThat(presence.onlineIds()).isEmpty();
    }

    @Test
    void anotherRequestExtendsTheirTime() {
        MovableClock clock = new MovableClock();
        PresenceService presence = new PresenceService(clock);
        presence.touch(1L);
        clock.advance(Duration.ofSeconds(100));
        presence.touch(1L);
        clock.advance(Duration.ofSeconds(100));

        assertThat(presence.isOnline(1L)).isTrue();
    }

    @Test
    void peopleAreTrackedSeparately() {
        MovableClock clock = new MovableClock();
        PresenceService presence = new PresenceService(clock);
        presence.touch(1L);
        clock.advance(Duration.ofSeconds(90));
        presence.touch(2L);
        clock.advance(Duration.ofSeconds(60));

        assertThat(presence.onlineIds()).containsExactly(2L);
    }
}
