package com.connectly.people;

import com.connectly.common.BadRequestException;
import com.connectly.common.PageResponse;
import com.connectly.presence.PresenceService;
import com.connectly.user.UserLocation;
import com.connectly.user.UserLocationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class PeopleService {

    private final PeopleRepository repository;
    private final UserLocationRepository locations;
    private final PresenceService presence;

    @Transactional(readOnly = true)
    public PageResponse<PersonResponse> search(Long viewerId, String text, PeopleScope scope, double radiusKm,
                                               String countryCode, String regionCode, Double maxDistanceKm,
                                               java.util.List<Long> interests, boolean friendsOnly, boolean onlineOnly,
                                               int page, int size) {
        if (scope == PeopleScope.ZONE && (countryCode == null || countryCode.isBlank())) {
            throw new BadRequestException("countryCode is required to list the people of a zone");
        }
        // Distances are measured from where the viewer really is; that position never leaves the server.
        UserLocation mine = locations.findByUserId(viewerId).orElse(null);
        boolean hasCenter = mine != null && mine.getRealLatitude() != null && mine.getRealLongitude() != null;
        if ((scope == PeopleScope.NEARBY || maxDistanceKm != null) && !hasCenter) {
            throw new BadRequestException("Set your location before searching for people nearby");
        }
        return repository.find(new PeopleRepository.Query(
                viewerId,
                text == null || text.isBlank() ? null : text.trim(),
                scope,
                hasCenter ? mine.getRealLatitude() : null,
                hasCenter ? mine.getRealLongitude() : null,
                radiusKm,
                countryCode,
                regionCode == null || regionCode.isBlank() ? null : regionCode,
                maxDistanceKm,
                interests,
                friendsOnly,
                onlineOnly,
                presence.onlineIds(),
                page,
                size));
    }
}
