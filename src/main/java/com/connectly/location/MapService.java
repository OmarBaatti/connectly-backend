package com.connectly.location;

import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class MapService {

    /** About how wide a group is on screen, in pixels: people closer than this on the map merge into one pin. */
    private static final double CELL_PIXELS = 60;
    /** Degrees of longitude per pixel at zoom 0 (512-pixel tiles, as the map draws them). */
    private static final double DEGREES_PER_PIXEL_AT_ZOOM_0 = 360.0 / 512;
    /** No grouping at all below this size: roughly one building. */
    private static final double MIN_CELL_DEGREES = 0.0001;

    private final MapPinRepository repository;

    public MapService(MapPinRepository repository) {
        this.repository = repository;
    }

    public List<MapPin> pins(Long viewerId, double west, double south, double east, double north, double zoom) {
        return repository.pins(viewerId, west, south, east, north, cellDegrees(zoom));
    }

    public List<MapPoint> points(Long viewerId) {
        return repository.points(viewerId);
    }

    /** The grid cell size for a zoom level: constant on screen, so it halves with every zoom step. */
    static double cellDegrees(double zoom) {
        return Math.max(MIN_CELL_DEGREES, CELL_PIXELS * DEGREES_PER_PIXEL_AT_ZOOM_0 / Math.pow(2, zoom));
    }
}
