package com.connectly.seed;

import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class CountryDataProviderTest {

    @Test
    void usesTheBundledSnapshotWhenTheApiIsUnreachable() {
        CountryApiClient unreachable = new CountryApiClient(RestClient.builder(), "http://localhost:1");
        CountryDataProvider provider = new CountryDataProvider(unreachable, JsonMapper.builder().build());

        List<CountryData> countries = provider.load();

        assertThat(countries).hasSizeGreaterThan(200);
        assertThat(countries).anySatisfy(c -> {
            assertThat(c.code()).isEqualTo("IT");
            assertThat(c.demonym()).isEqualTo("Italian");
        });
    }
}
