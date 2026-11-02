package com.connectly.geo;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "countries")
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Country {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** ISO 3166-1 alpha-2, e.g. "IT". */
    @Column(nullable = false, unique = true, length = 2)
    private String code;

    @Column(nullable = false)
    private String name;

    /** Used for chat badges, e.g. "Italian". */
    @Column(nullable = false)
    private String demonym;

    private String flagUrl;
    private Double latitude;
    private Double longitude;

    public Country(String code, String name, String demonym, String flagUrl, Double latitude, Double longitude) {
        this.code = code;
        this.name = name;
        this.demonym = demonym;
        this.flagUrl = flagUrl;
        this.latitude = latitude;
        this.longitude = longitude;
    }
}
