package com.connectly.seed;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.List;

/**
 * Third-party API #1: public countries list (name, demonym, flag, coordinates).
 * The legacy REST Countries API was shut down and its replacement needs a key, so this uses
 * apicountries.com, which needs none.
 */
@Component
public class CountryApiClient {

    private final RestClient restClient;

    public CountryApiClient(RestClient.Builder builder, @Value("${app.countries.api-url}") String baseUrl) {
        this.restClient = builder.baseUrl(baseUrl).build();
    }

    public List<CountryData> fetchAll() {
        List<ApiCountry> countries = restClient.get()
                .uri("/countries")
                .retrieve()
                .body(new ParameterizedTypeReference<List<ApiCountry>>() {
                });
        if (countries == null) {
            return List.of();
        }
        return countries.stream()
                .filter(c -> c.alpha2Code() != null && c.name() != null)
                .map(ApiCountry::toCountryData)
                .toList();
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record ApiCountry(String alpha2Code, String name, String demonym, Flags flags, List<Double> latlng) {

        @JsonIgnoreProperties(ignoreUnknown = true)
        record Flags(String png) {
        }

        CountryData toCountryData() {
            Double lat = latlng != null && latlng.size() == 2 ? latlng.get(0) : null;
            Double lng = latlng != null && latlng.size() == 2 ? latlng.get(1) : null;
            return new CountryData(
                    alpha2Code,
                    name,
                    demonym == null || demonym.isBlank() ? name : demonym,
                    flags == null ? null : flags.png(),
                    lat,
                    lng);
        }
    }
}
