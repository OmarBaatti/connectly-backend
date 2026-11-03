package com.connectly.chat;

import com.connectly.common.PlainText;
import com.connectly.common.NotFoundException;
import com.connectly.common.PageResponse;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/rooms")
@RequiredArgsConstructor
public class RoomController {

    private final RoomQueryRepository rooms;

    @GetMapping
    public PageResponse<RoomResponse> list(
            @RequestParam(required = false) RoomType type,
            @RequestParam(required = false) @Size(max = 50) @PlainText String q,
            @RequestParam(required = false) @Pattern(regexp = "^[A-Za-z]{2}$", message = "must be a 2-letter country code") String countryCode,
            @RequestParam(defaultValue = "NAME") RoomSort sort,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return rooms.search(type, q, countryCode, sort, page, size);
    }

    @GetMapping("/{id}")
    public RoomResponse get(@PathVariable Long id) {
        return rooms.findById(id).orElseThrow(() -> new NotFoundException("Room not found"));
    }
}
