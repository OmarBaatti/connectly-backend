package com.connectly.location;

import com.connectly.common.BadRequestException;
import com.connectly.common.NotFoundException;
import com.connectly.common.PageResponse;
import com.connectly.common.TooManyRequestsException;
import com.connectly.geo.Country;
import com.connectly.geo.CountryRepository;
import com.connectly.geo.Region;
import com.connectly.user.LocationMode;
import com.connectly.user.User;
import com.connectly.user.UserLocation;
import com.connectly.user.UserLocationRepository;
import com.connectly.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;

/**
 * Location privacy rules:
 * <ul>
 *   <li>The real position is stored but never returned by any endpoint.</li>
 *   <li>The shifted position is generated once, stored, and always read back as stored, so
 *       refreshing cannot be used to triangulate the real point. It is generated for every
 *       mode, which makes switching modes instant and never produces a new sample.</li>
 *   <li>It is regenerated only when the real position moves more than {@value #KEEP_RADIUS_KM}
 *       km from the one it was generated for.</li>
 *   <li>The position can change at most once every 24 hours.</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
public class LocationService {

    static final Duration COOLDOWN = Duration.ofHours(24);
    static final double KEEP_RADIUS_KM = 10.0;
    /** Positions closer than this count as "the same place": no cooldown, no geocoding. */
    static final double SAME_PLACE_KM = 1.0;

    private final UserLocationRepository locationRepository;
    private final UserRepository userRepository;
    private final CountryRepository countryRepository;
    private final ReverseGeocoder geocoder;
    private final RegionResolver regionResolver;
    private final PositionShifter shifter;
    private final NearbyRepository nearbyRepository;

    @Transactional(readOnly = true)
    public LocationResponse get(Long userId) {
        return toResponse(locationFor(userId));
    }

    @Transactional
    public LocationResponse update(Long userId, UpdateLocationRequest request) {
        UserLocation location = locationFor(userId);
        boolean hasLatitude = request.latitude() != null;
        boolean hasLongitude = request.longitude() != null;
        if (hasLatitude != hasLongitude) {
            throw new BadRequestException("latitude and longitude must be sent together");
        }
        if (hasLatitude) {
            changePosition(location, new GeoPoint(request.latitude(), request.longitude()));
        } else if (request.mode() != LocationMode.ANONYMOUS && location.getRealLatitude() == null) {
            throw new BadRequestException("This mode needs a position: send latitude and longitude");
        }
        location.setMode(request.mode());
        location.setUpdatedAt(Instant.now());
        return toResponse(location);
    }

    /** Forgets everything stored about the user's position. */
    @Transactional
    public void clear(Long userId) {
        UserLocation location = locationFor(userId);
        location.setMode(LocationMode.ANONYMOUS);
        location.setRealLatitude(null);
        location.setRealLongitude(null);
        location.setPublicLatitude(null);
        location.setPublicLongitude(null);
        location.setCountry(null);
        location.setRegion(null);
        location.setPositionUpdatedAt(null);
        location.setUpdatedAt(Instant.now());
    }

    @Transactional(readOnly = true)
    public PageResponse<NearbyUserResponse> nearby(Long userId, double radiusKm, int page, int size) {
        UserLocation me = locationFor(userId);
        if (me.getRealLatitude() == null) {
            throw new BadRequestException("Set your location before searching for people nearby");
        }
        GeoPoint center = new GeoPoint(me.getRealLatitude(), me.getRealLongitude());
        return nearbyRepository.findNear(userId, center, radiusKm, page, size);
    }

    /** The location as strangers see it, or null for anonymous users. */
    public PublicLocation publicLocationOf(UserLocation location) {
        if (location == null || location.getMode() == LocationMode.ANONYMOUS || location.getCountry() == null) {
            return null;
        }
        boolean showPoint = location.getMode() == LocationMode.SHIFTED;
        return new PublicLocation(
                location.getMode(),
                location.getCountry().getCode(),
                location.getCountry().getName(),
                location.getRegion() == null ? null : location.getRegion().getName(),
                showPoint ? location.getPublicLatitude() : null,
                showPoint ? location.getPublicLongitude() : null);
    }

    private void changePosition(UserLocation location, GeoPoint target) {
        GeoPoint current = realPosition(location);
        if (current != null && GeoMath.distanceKm(current, target) <= SAME_PLACE_KM) {
            return;
        }
        Instant now = Instant.now();
        if (current != null && location.getPositionUpdatedAt() != null
                && location.getPositionUpdatedAt().plus(COOLDOWN).isAfter(now)) {
            throw new TooManyRequestsException("Your position can only be changed once every 24 hours");
        }

        // Ask the external service before touching anything, so a failure changes nothing.
        ResolvedPlace place = geocoder.reverse(target);
        Country country = countryRepository.findByCode(place.countryCode())
                .orElseThrow(() -> new BadRequestException("That country is not supported"));
        Region region = regionResolver.resolve(country, place.regionName());

        boolean needsNewShift = current == null
                || location.getPublicLatitude() == null
                || GeoMath.distanceKm(current, target) > KEEP_RADIUS_KM;
        if (needsNewShift) {
            GeoPoint shifted = shifter.shift(target);
            location.setRealLatitude(target.latitude());
            location.setRealLongitude(target.longitude());
            location.setPublicLatitude(shifted.latitude());
            location.setPublicLongitude(shifted.longitude());
        }
        location.setCountry(country);
        location.setRegion(region);
        location.setPositionUpdatedAt(now);
    }

    private GeoPoint realPosition(UserLocation location) {
        if (location.getRealLatitude() == null || location.getRealLongitude() == null) {
            return null;
        }
        return new GeoPoint(location.getRealLatitude(), location.getRealLongitude());
    }

    private UserLocation locationFor(Long userId) {
        return locationRepository.findByUserId(userId).orElseGet(() -> {
            User user = userRepository.findById(userId)
                    .orElseThrow(() -> new NotFoundException("User not found"));
            return locationRepository.save(new UserLocation(user));
        });
    }

    private LocationResponse toResponse(UserLocation location) {
        Country country = location.getCountry();
        Region region = location.getRegion();
        Instant updated = location.getPositionUpdatedAt();
        return new LocationResponse(
                location.getMode(),
                country == null ? null : country.getCode(),
                country == null ? null : country.getName(),
                region == null ? null : region.getName(),
                location.getPublicLatitude(),
                location.getPublicLongitude(),
                updated,
                updated == null ? null : updated.plus(COOLDOWN));
    }
}
