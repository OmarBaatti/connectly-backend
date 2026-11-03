package com.connectly.location;

import com.connectly.common.BadRequestException;
import com.connectly.security.AuthenticatedUser;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
import java.util.List;

@RestController
@RequestMapping("/api/map")
@RequiredArgsConstructor
@Validated
public class MapController {

    private final MapService mapService;

    /**
     * Everyone who shows an approximate position, ungrouped, for a client that groups the pins itself (the web app does,
     * so panning and zooming need no further requests). Cacheable for a few seconds.
     */
    @GetMapping("/people")
    public ResponseEntity<List<MapPoint>> people(@AuthenticationPrincipal AuthenticatedUser principal) {
        return ResponseEntity.ok().cacheControl(CacheControl.maxAge(Duration.ofSeconds(10)).cachePrivate()).body(mapService.points(principal.id()));
    }

    /**
     * The people visible in a map area, grouped by how far the map is zoomed in. {@code west > east} means the
     * area crosses the date line. Only people who chose to show an approximate position appear.
     */
    @GetMapping("/pins")
    public List<MapPin> pins(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @RequestParam @DecimalMin("-180") @DecimalMax("180") double west,
            @RequestParam @DecimalMin("-90") @DecimalMax("90") double south,
            @RequestParam @DecimalMin("-180") @DecimalMax("180") double east,
            @RequestParam @DecimalMin("-90") @DecimalMax("90") double north,
            @RequestParam @DecimalMin("0") @DecimalMax("22") double zoom) {
        if (south > north) {
            throw new BadRequestException("south must not be above north");
        }
        return mapService.pins(principal.id(), west, south, east, north, zoom);
    }
}
