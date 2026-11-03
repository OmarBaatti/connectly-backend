package com.connectly.user;

import com.connectly.geo.Country;
import com.connectly.geo.Region;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/**
 * A user's location settings. The real coordinates are private and must never be returned by
 * any endpoint. The public coordinates are generated once and stored, so reading them twice
 * always gives the same point (no triangulation by refreshing).
 */
@Entity
@Table(name = "user_locations", indexes = @Index(name = "idx_user_locations_map", columnList = "mode, public_latitude, public_longitude"))
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class UserLocation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false, unique = true)
    private User user;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private LocationMode mode = LocationMode.ANONYMOUS;

    /** Private. */
    private Double realLatitude;
    /** Private. */
    private Double realLongitude;

    /** Shifted point shown to others. */
    private Double publicLatitude;
    private Double publicLongitude;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "country_id")
    private Country country;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "region_id")
    private Region region;

    /** When the position (not just the mode) last changed; limits how often it can change. */
    private Instant positionUpdatedAt;

    @Column(nullable = false)
    private Instant updatedAt = Instant.now();

    public UserLocation(User user) {
        this.user = user;
    }
}
