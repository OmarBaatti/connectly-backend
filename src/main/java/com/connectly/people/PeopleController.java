package com.connectly.people;

import com.connectly.common.PageResponse;
import com.connectly.common.PlainText;
import com.connectly.security.AuthenticatedUser;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/people")
@RequiredArgsConstructor
@Validated
public class PeopleController {

    private final PeopleService peopleService;

    /**
     * The people list: everyone who chose to be listed, or a scope of them (nearby, in a country or region, friends,
     * online), optionally narrowed by a name or username search. Besides the scope, filters combine: a country or region,
     * a largest distance in kilometres (measured from the caller to the other person's approximate pin), interests shared
     * with any of the given subjects, friends only, online only. Online people come first.
     */
    @GetMapping
    public PageResponse<PersonResponse> people(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @RequestParam(required = false) @Size(max = 50) @PlainText String q,
            @RequestParam(defaultValue = "ALL") PeopleScope scope,
            @RequestParam(defaultValue = "100") @DecimalMin("1") @DecimalMax("500") double radiusKm,
            @RequestParam(required = false) @Pattern(regexp = "^[A-Za-z]{2}$", message = "must be a 2-letter country code") String countryCode,
            @RequestParam(required = false) @Size(max = 40) @Pattern(regexp = "^[A-Za-z0-9_.-]*$", message = "is not a region code") String regionCode,
            @RequestParam(required = false) @DecimalMin("1") @DecimalMax("20000") Double maxDistanceKm,
            @RequestParam(required = false) @Size(max = 10) List<Long> interests,
            @RequestParam(defaultValue = "false") boolean friendsOnly,
            @RequestParam(defaultValue = "false") boolean onlineOnly,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(50) int size) {
        return peopleService.search(principal.id(), q, scope, radiusKm, countryCode, regionCode, maxDistanceKm,
                interests == null ? List.of() : interests, friendsOnly, onlineOnly, page, size);
    }
}
