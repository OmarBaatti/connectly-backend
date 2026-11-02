package com.connectly.graphql;

import com.connectly.chat.MessageResponse;
import com.connectly.chat.MessageService;
import com.connectly.chat.RoomResponse;
import com.connectly.common.CursorPage;
import com.connectly.security.AuthenticatedUser;
import lombok.RequiredArgsConstructor;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.SchemaMapping;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;

/**
 * Field resolvers for the room types. A GraphQL interface field has to be resolved on each
 * concrete type, so there is one method per type, all delegating to the same code. Resolving
 * {@code messages} here is what lets a client ask for rooms and their latest messages, with
 * authors and badges, in a single request.
 */
@Controller
@RequiredArgsConstructor
public class GraphQlRoomFields {

    public record CountryView(String code, String name, String flagUrl) {
    }

    private final MessageService messageService;

    // --- messages --------------------------------------------------------------------------

    @SchemaMapping(typeName = "GlobalRoom", field = "messages")
    public CursorPage<MessageResponse> globalMessages(RoomResponse room, @Argument Long before, @Argument int size,
                                                      @AuthenticationPrincipal AuthenticatedUser me) {
        return messages(room, before, size, me);
    }

    @SchemaMapping(typeName = "CountryRoom", field = "messages")
    public CursorPage<MessageResponse> countryMessages(RoomResponse room, @Argument Long before, @Argument int size,
                                                       @AuthenticationPrincipal AuthenticatedUser me) {
        return messages(room, before, size, me);
    }

    @SchemaMapping(typeName = "RegionRoom", field = "messages")
    public CursorPage<MessageResponse> regionMessages(RoomResponse room, @Argument Long before, @Argument int size,
                                                      @AuthenticationPrincipal AuthenticatedUser me) {
        return messages(room, before, size, me);
    }

    @SchemaMapping(typeName = "InterestRoom", field = "messages")
    public CursorPage<MessageResponse> interestMessages(RoomResponse room, @Argument Long before, @Argument int size,
                                                        @AuthenticationPrincipal AuthenticatedUser me) {
        return messages(room, before, size, me);
    }

    // --- country ---------------------------------------------------------------------------

    @SchemaMapping(typeName = "CountryRoom", field = "country")
    public CountryView countryOfCountryRoom(RoomResponse room) {
        return country(room);
    }

    @SchemaMapping(typeName = "RegionRoom", field = "country")
    public CountryView countryOfRegionRoom(RoomResponse room) {
        return country(room);
    }

    @SchemaMapping(typeName = "InterestRoom", field = "country")
    public CountryView countryOfInterestRoom(RoomResponse room) {
        return country(room);
    }

    private CursorPage<MessageResponse> messages(RoomResponse room, Long before, int size, AuthenticatedUser me) {
        GraphQlQueryController.range("size", size, 1, 100);
        if (before != null && before < 1) {
            throw new com.connectly.common.BadRequestException("before must be a message id");
        }
        return messageService.list(me.id(), room.id(), before, size);
    }

    private CountryView country(RoomResponse room) {
        return room.countryCode() == null ? null : new CountryView(room.countryCode(), room.countryName(), room.flagUrl());
    }
}
