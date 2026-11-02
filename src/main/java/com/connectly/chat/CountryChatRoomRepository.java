package com.connectly.chat;

import com.connectly.geo.Country;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface CountryChatRoomRepository extends JpaRepository<CountryChatRoom, Long> {

    Optional<CountryChatRoom> findByCountry(Country country);

    boolean existsByCountry(Country country);
}
