package com.connectly.zone;

import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Links the map to the chats. The polygons themselves are static files owned by the frontend; this says which
 * chat room each country and region opens.
 */
@RestController
@RequestMapping("/api/zones")
@RequiredArgsConstructor
public class ZoneController {

    private final ZoneService zoneService;

    /** The global room and every country with the room it opens. */
    @GetMapping
    public ZonesResponse zones() {
        return zoneService.zones();
    }

    /** The regions of one country that have a polygon on the map, each with the room it opens. */
    @GetMapping("/countries/{code}/regions")
    public List<ZoneRegionResponse> regions(@PathVariable String code) {
        return zoneService.regionsOf(code);
    }
}
