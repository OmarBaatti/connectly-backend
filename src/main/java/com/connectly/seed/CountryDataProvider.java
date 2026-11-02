package com.connectly.seed;

import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;

/** Loads countries from the API, falling back to the snapshot bundled in the jar when it is down. */
@Component
@Slf4j
public class CountryDataProvider {

    private static final String SNAPSHOT = "seed/countries.json";

    private final CountryApiClient apiClient;
    private final JsonMapper jsonMapper;

    public CountryDataProvider(CountryApiClient apiClient, JsonMapper jsonMapper) {
        this.apiClient = apiClient;
        this.jsonMapper = jsonMapper;
    }

    public List<CountryData> load() {
        try {
            List<CountryData> countries = apiClient.fetchAll();
            if (!countries.isEmpty()) {
                log.info("Loaded {} countries from the API", countries.size());
                return countries;
            }
            log.warn("Countries API returned no data, using the bundled snapshot");
        } catch (RuntimeException e) {
            log.warn("Countries API unavailable ({}), using the bundled snapshot", e.getMessage());
        }
        return loadSnapshot();
    }

    private List<CountryData> loadSnapshot() {
        try (InputStream in = new ClassPathResource(SNAPSHOT).getInputStream()) {
            return jsonMapper.readValue(in, new TypeReference<List<CountryData>>() {
            });
        } catch (IOException e) {
            throw new IllegalStateException("Cannot read " + SNAPSHOT, e);
        }
    }
}
