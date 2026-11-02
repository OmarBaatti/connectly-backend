package com.connectly.location;

import com.connectly.common.BadRequestException;
import com.connectly.common.ServiceUnavailableException;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.Arrays;

/**
 * Third-party API #2: OpenStreetMap Nominatim reverse geocoding. Free and keyless, but its
 * usage policy asks for an identifying User-Agent and at most one request per second, which
 * {@link #throttle()} enforces.
 */
@Component
@Slf4j
public class NominatimClient implements ReverseGeocoder {

    private static final long MIN_INTERVAL_MILLIS = 1100;

    private final RestClient restClient;
    private long lastCallAt;

    public NominatimClient(RestClient.Builder builder, GeocodingProperties properties) {
        this.restClient = builder
                .baseUrl(properties.baseUrl())
                .defaultHeader(HttpHeaders.USER_AGENT, properties.userAgent())
                .build();
    }

    @Override
    public ResolvedPlace reverse(GeoPoint point) {
        throttle();
        Response response;
        try {
            response = restClient.get()
                    .uri(uri -> uri.path("/reverse")
                            .queryParam("format", "jsonv2")
                            .queryParam("lat", point.latitude())
                            .queryParam("lon", point.longitude())
                            .queryParam("zoom", 5)
                            .queryParam("addressdetails", 1)
                            .queryParam("accept-language", "en")
                            .build())
                    .retrieve()
                    .body(Response.class);
        } catch (RestClientException e) {
            log.warn("Nominatim request failed: {}", e.getMessage());
            throw new ServiceUnavailableException("The geocoding service is not available right now");
        }
        if (response == null || response.address() == null || isBlank(response.address().countryCode())) {
            throw new BadRequestException("That position is not inside any country");
        }
        Address address = response.address();
        String region = Arrays.stream(new String[]{address.state(), address.region(), address.province(),
                        address.stateDistrict(), address.county()})
                .filter(name -> !isBlank(name))
                .findFirst()
                .orElse(null);
        return new ResolvedPlace(address.countryCode().toUpperCase(), region);
    }

    private synchronized void throttle() {
        long wait = lastCallAt + MIN_INTERVAL_MILLIS - System.currentTimeMillis();
        if (wait > 0) {
            try {
                Thread.sleep(wait);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        lastCallAt = System.currentTimeMillis();
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Response(Address address) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Address(
            @JsonProperty("country_code") String countryCode,
            String state,
            String region,
            String province,
            @JsonProperty("state_district") String stateDistrict,
            String county) {
    }
}
