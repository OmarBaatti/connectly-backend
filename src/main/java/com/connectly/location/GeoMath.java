package com.connectly.location;

/** Spherical-earth formulas, accurate to a fraction of a percent, which is plenty here. */
public final class GeoMath {

    public static final double EARTH_RADIUS_KM = 6371.0088;

    private GeoMath() {
    }

    /** Great-circle distance (haversine formula). */
    public static double distanceKm(GeoPoint a, GeoPoint b) {
        double lat1 = Math.toRadians(a.latitude());
        double lat2 = Math.toRadians(b.latitude());
        double dLat = lat2 - lat1;
        double dLon = Math.toRadians(b.longitude() - a.longitude());
        double h = Math.pow(Math.sin(dLat / 2), 2) + Math.cos(lat1) * Math.cos(lat2) * Math.pow(Math.sin(dLon / 2), 2);
        return 2 * EARTH_RADIUS_KM * Math.asin(Math.min(1.0, Math.sqrt(h)));
    }

    /** The point reached by travelling {@code distanceKm} from {@code start} along a bearing. */
    public static GeoPoint destination(GeoPoint start, double distanceKm, double bearingRadians) {
        double angular = distanceKm / EARTH_RADIUS_KM;
        double lat1 = Math.toRadians(start.latitude());
        double lon1 = Math.toRadians(start.longitude());
        double lat2 = Math.asin(Math.sin(lat1) * Math.cos(angular)
                + Math.cos(lat1) * Math.sin(angular) * Math.cos(bearingRadians));
        double lon2 = lon1 + Math.atan2(
                Math.sin(bearingRadians) * Math.sin(angular) * Math.cos(lat1),
                Math.cos(angular) - Math.sin(lat1) * Math.sin(lat2));
        double longitude = ((Math.toDegrees(lon2) + 540) % 360) - 180;
        return new GeoPoint(Math.toDegrees(lat2), longitude);
    }
}
