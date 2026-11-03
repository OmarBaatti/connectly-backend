package com.connectly.graphql;

import com.connectly.common.PlainTextValidator;
import com.connectly.chat.CategoryResponse;
import com.connectly.chat.CategoryService;
import com.connectly.chat.RoomQueryRepository;
import com.connectly.chat.RoomResponse;
import com.connectly.chat.RoomSort;
import com.connectly.chat.RoomType;
import com.connectly.common.BadRequestException;
import com.connectly.common.PageResponse;
import com.connectly.security.AuthenticatedUser;
import com.connectly.stats.StatsResponses.DailyPoint;
import com.connectly.stats.StatsResponses.MyStats;
import com.connectly.stats.StatsResponses.RoomActivity;
import com.connectly.stats.StatsService;
import com.connectly.user.PublicUserResponse;
import com.connectly.user.UserRepository;
import com.connectly.user.UserResponse;
import com.connectly.user.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.graphql.data.method.annotation.SchemaMapping;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;

import java.util.ArrayList;
import java.util.List;

/**
 * The read side of the GraphQL API. Each method is a resolver that hands the work to the same
 * services the REST controllers use, so both APIs follow the same rules. Argument limits are
 * checked here because GraphQL itself only checks types.
 */
@Controller
@RequiredArgsConstructor
public class GraphQlQueryController {

    private final UserService userService;
    private final UserRepository userRepository;
    private final RoomQueryRepository roomQueries;
    private final CategoryService categoryService;
    private final StatsService statsService;

    @QueryMapping
    public UserResponse me(@AuthenticationPrincipal AuthenticatedUser principal) {
        return userService.getMe(principal.id());
    }

    /** A field resolver: the numbers are only computed when a query asks for {@code me { stats }}. */
    @SchemaMapping(typeName = "Me", field = "stats")
    public MyStats stats(UserResponse me) {
        return statsService.mine(me.id());
    }

    @QueryMapping
    public PublicUserResponse user(@AuthenticationPrincipal AuthenticatedUser principal, @Argument Long id) {
        return userService.getPublicProfile(principal.id(), id);
    }

    @QueryMapping
    public PageResponse<RoomResponse> rooms(@Argument RoomType type, @Argument String text, @Argument String countryCode,
                                            @Argument RoomSort sort, @Argument int page, @Argument int size) {
        range("page", page, 0, Integer.MAX_VALUE);
        range("size", size, 1, 100);
        if (text != null && (text.length() > 50 || !PlainTextValidator.isPlain(text, false))) {
            throw new BadRequestException("text must be at most 50 plain characters");
        }
        if (countryCode != null && !countryCode.matches("^[A-Za-z]{2}$")) {
            throw new BadRequestException("countryCode must be a 2-letter country code");
        }
        return roomQueries.search(type, text, countryCode, sort, page, size);
    }

    /** Null when the room does not exist, which is how a nullable GraphQL field says "not found". */
    @QueryMapping
    public RoomResponse room(@Argument Long id) {
        return roomQueries.findById(id).orElse(null);
    }

    @QueryMapping
    public List<CategoryResponse> categories() {
        return categoryService.list();
    }

    @QueryMapping
    public List<RoomActivity> topRooms(@Argument int days, @Argument RoomType type, @Argument int limit) {
        range("days", days, 1, 90);
        range("limit", limit, 1, 100);
        return statsService.topRooms(days, type, limit);
    }

    @QueryMapping
    public List<DailyPoint> roomActivity(@Argument Long roomId, @Argument int days) {
        range("days", days, 1, 90);
        return statsService.roomActivity(roomId, days);
    }

    /** Returns users and rooms mixed in one list: the schema declares the result a union. */
    @QueryMapping
    public List<Object> search(@Argument String text, @Argument int limit) {
        range("limit", limit, 1, 20);
        String query = text.trim();
        if (query.isEmpty() || query.length() > 50 || !PlainTextValidator.isPlain(query, false)) {
            throw new BadRequestException("text must be 1-50 characters");
        }
        List<Object> hits = new ArrayList<>();
        userRepository.findByUsernameContainingIgnoreCaseOrderByUsername(query, PageRequest.of(0, limit))
                .forEach(user -> hits.add(new UserHit(user.getId(), user.getUsername(), user.getProfileImageUrl())));
        hits.addAll(roomQueries.search(null, query, null, RoomSort.NAME, 0, limit).content());
        return hits;
    }

    static void range(String name, int value, int min, int max) {
        if (value < min || value > max) {
            throw new BadRequestException(name + " must be between " + min + " and " + max);
        }
    }
}
