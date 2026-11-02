package com.connectly.location;

import com.connectly.common.PageResponse;
import com.connectly.security.AuthenticatedUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/users")
@RequiredArgsConstructor
public class LocationController {

    private final LocationService locationService;

    @GetMapping("/me/location")
    public LocationResponse get(@AuthenticationPrincipal AuthenticatedUser principal) {
        return locationService.get(principal.id());
    }

    @PutMapping("/me/location")
    public LocationResponse update(@AuthenticationPrincipal AuthenticatedUser principal,
                                   @Valid @RequestBody UpdateLocationRequest request) {
        return locationService.update(principal.id(), request);
    }

    @DeleteMapping("/me/location")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void clear(@AuthenticationPrincipal AuthenticatedUser principal) {
        locationService.clear(principal.id());
    }

    @GetMapping("/nearby")
    public PageResponse<NearbyUserResponse> nearby(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @RequestParam(defaultValue = "50") @DecimalMin("1") @DecimalMax("500") double radiusKm,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(50) int size) {
        return locationService.nearby(principal.id(), radiusKm, page, size);
    }
}
