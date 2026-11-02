package com.connectly.geo;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface RegionRepository extends JpaRepository<Region, Long> {

    List<Region> findByCountry(Country country);

    @Query("select r from Region r join fetch r.country")
    List<Region> findAllWithCountry();
}
