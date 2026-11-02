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

    public Region(String name, Country country) {
        this.name = name;
        this.country = country;
    }
}
