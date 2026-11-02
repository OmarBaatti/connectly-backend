package com.connectly.chat;

import com.connectly.user.LocationMode;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class BadgeCalculatorTest {

    private static final long ITALY = 1, FRANCE = 2, LOMBARDY = 10, LAZIO = 11, BRITTANY = 20;

    private static final RoomContext GLOBAL = new RoomContext(RoomType.GLOBAL, null, null);
    private static final RoomContext GLOBAL_INTEREST = new RoomContext(RoomType.INTEREST, null, null);
    private static final RoomContext ITALY_ROOM = new RoomContext(RoomType.COUNTRY, ITALY, null);
    private static final RoomContext ITALY_INTEREST = new RoomContext(RoomType.INTEREST, ITALY, null);
    private static final RoomContext LAZIO_ROOM = new RoomContext(RoomType.REGION, ITALY, LAZIO);

    private static final AuthorContext ROMAN = new AuthorContext(LocationMode.SHIFTED, ITALY, LAZIO, "Italian");
    private static final AuthorContext MILANESE = new AuthorContext(LocationMode.REGION_ONLY, ITALY, LOMBARDY, "Italian");
    private static final AuthorContext BRETON = new AuthorContext(LocationMode.SHIFTED, FRANCE, BRITTANY, "French");
    private static final AuthorContext HIDDEN = new AuthorContext(LocationMode.ANONYMOUS, ITALY, LAZIO, "Italian");

    @Test
    void inTheGlobalChatPeopleShowTheirNationalityAndAnonymousUsersStayAnonymous() {
        assertThat(BadgeCalculator.badgeFor(GLOBAL, ROMAN)).isEqualTo(Badge.demonym("Italian"));
        assertThat(BadgeCalculator.badgeFor(GLOBAL, BRETON)).isEqualTo(Badge.demonym("French"));
        assertThat(BadgeCalculator.badgeFor(GLOBAL, HIDDEN)).isEqualTo(Badge.ANONYMOUS);
        assertThat(BadgeCalculator.badgeFor(GLOBAL_INTEREST, MILANESE)).isEqualTo(Badge.demonym("Italian"));
        assertThat(BadgeCalculator.badgeFor(GLOBAL_INTEREST, HIDDEN)).isEqualTo(Badge.ANONYMOUS);
    }

    @Test
    void inACountryChatPeopleAreConationalOrForeigner() {
        assertThat(BadgeCalculator.badgeFor(ITALY_ROOM, ROMAN)).isEqualTo(Badge.CONNATIONAL);
        assertThat(BadgeCalculator.badgeFor(ITALY_ROOM, MILANESE)).isEqualTo(Badge.CONNATIONAL);
        assertThat(BadgeCalculator.badgeFor(ITALY_ROOM, BRETON)).isEqualTo(Badge.FOREIGNER);
        assertThat(BadgeCalculator.badgeFor(ITALY_ROOM, HIDDEN)).isEqualTo(Badge.FOREIGNER);
        assertThat(BadgeCalculator.badgeFor(ITALY_INTEREST, ROMAN)).isEqualTo(Badge.CONNATIONAL);
        assertThat(BadgeCalculator.badgeFor(ITALY_INTEREST, BRETON)).isEqualTo(Badge.FOREIGNER);
    }

    @Test
    void inARegionChatLocalsComeFirstThenCountrymenByNationalityThenForeigners() {
        assertThat(BadgeCalculator.badgeFor(LAZIO_ROOM, ROMAN)).isEqualTo(Badge.LOCAL);
        assertThat(BadgeCalculator.badgeFor(LAZIO_ROOM, MILANESE)).isEqualTo(Badge.demonym("Italian"));
        assertThat(BadgeCalculator.badgeFor(LAZIO_ROOM, BRETON)).isEqualTo(Badge.FOREIGNER);
        assertThat(BadgeCalculator.badgeFor(LAZIO_ROOM, HIDDEN)).isEqualTo(Badge.FOREIGNER);
    }

    @Test
    void authorsWithoutAStoredLocationAreTreatedAsAnonymous() {
        assertThat(BadgeCalculator.badgeFor(GLOBAL, AuthorContext.UNKNOWN)).isEqualTo(Badge.ANONYMOUS);
        assertThat(BadgeCalculator.badgeFor(ITALY_ROOM, AuthorContext.UNKNOWN)).isEqualTo(Badge.FOREIGNER);
        assertThat(BadgeCalculator.badgeFor(LAZIO_ROOM, AuthorContext.UNKNOWN)).isEqualTo(Badge.FOREIGNER);
    }

    @Test
    void aUserWithACountryButNoRegionIsACountrymanNotALocal() {
        AuthorContext noRegion = new AuthorContext(LocationMode.REGION_ONLY, ITALY, null, "Italian");

        assertThat(BadgeCalculator.badgeFor(LAZIO_ROOM, noRegion)).isEqualTo(Badge.demonym("Italian"));
    }
}
