package com.connectly.zone;

import com.connectly.chat.ChatRoom;
import com.connectly.chat.GlobalChatRoomRepository;
import com.connectly.common.NotFoundException;
import com.connectly.geo.CountryRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ZoneService {

    private final ZoneRepository zones;
    private final CountryRepository countries;
    private final GlobalChatRoomRepository globalRooms;

    public ZonesResponse zones() {
        Long globalRoomId = globalRooms.findAll().stream().findFirst().map(ChatRoom::getId)
                .orElseThrow(() -> new NotFoundException("The global chat room does not exist"));
        return new ZonesResponse(globalRoomId, zones.countries());
    }

    public List<ZoneRegionResponse> regionsOf(String countryCode) {
        String code = countryCode.toUpperCase(Locale.ROOT);
        if (countries.findByCode(code).isEmpty()) {
            throw new NotFoundException("Country not found");
        }
        return zones.regionsOf(code);
    }
}
