package com.connectly.zone;

import com.connectly.chat.CountryChatRoom;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import java.util.List;

/** Read-only queries that join the geography to its chat rooms. */
public interface ZoneRepository extends Repository<CountryChatRoom, Long> {

    @Query("""
            select new com.connectly.zone.ZoneCountryResponse(c.code, c.name, rc.id,
                (select count(r) from Region r where r.country = c and r.code is not null))
            from CountryChatRoom rc join rc.country c
            order by c.name
            """)
    List<ZoneCountryResponse> countries();

    @Query("""
            select new com.connectly.zone.ZoneRegionResponse(r.code, r.name, rc.id)
            from RegionChatRoom rc join rc.region r
            where r.country.code = :countryCode and r.code is not null
            order by r.name
            """)
    List<ZoneRegionResponse> regionsOf(@Param("countryCode") String countryCode);
}
