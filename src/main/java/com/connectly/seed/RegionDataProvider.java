package com.connectly.seed;

import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;

/**
 * Reads the regions list bundled in the jar. It comes from the GeoNames admin1 codes file
 * (CC BY 4.0, https://www.geonames.org), which lists the first-level divisions of every country, plus the
 * regions that Natural Earth draws and GeoNames lacks. Each region that has a map polygon carries its code.
 */
@Component
public class RegionDataProvider {

    private static final String SNAPSHOT = "seed/regions.json";

    private final JsonMapper jsonMapper;

    public RegionDataProvider(JsonMapper jsonMapper) {
        this.jsonMapper = jsonMapper;
    }

    public List<RegionData> load() {
        try (InputStream in = new ClassPathResource(SNAPSHOT).getInputStream()) {
            return jsonMapper.readValue(in, new TypeReference<List<RegionData>>() {
            });
        } catch (IOException e) {
            throw new IllegalStateException("Cannot read " + SNAPSHOT, e);
        }
    }
}
