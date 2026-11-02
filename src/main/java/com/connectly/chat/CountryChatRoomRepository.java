package com.connectly.chat;

import com.connectly.geo.Country;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CountryChatRoomRepository extends JpaRepository<CountryChatRoom, Long> {

    boolean existsByCountry(Country country);
}
