package com.connectly.geo;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** First-level administrative area (e.g. Lombardy). Created together with its chat room. */
@Entity
@Table(name = "regions", uniqueConstraints = @UniqueConstraint(columnNames = {"country_id", "name"}))
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Region {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String name;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "country_id", nullable = false)
    private Country country;

    /** Code of the polygon that draws this region on the map (Natural Earth). Null for a region with no polygon. */
    @Column(unique = true, length = 40)
    private String code;

    public Region(String name, Country country) {
        this.name = name;
        this.country = country;
    }

    public Region(String name, Country country, String code) {
        this(name, country);
        this.code = code;
    }
}
