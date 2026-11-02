package com.connectly.location;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class RegionResolverTest {

    @Test
    void namesThatDifferOnlyInAccentsCaseAndPunctuationMatch() {
        assertThat(RegionResolver.normalize("Île-de-France")).isEqualTo(RegionResolver.normalize("Ile de France"));
        assertThat(RegionResolver.normalize("EMILIA-ROMAGNA")).isEqualTo(RegionResolver.normalize("Emilia Romagna"));
        assertThat(RegionResolver.normalize("Düsseldorf")).isEqualTo("dusseldorf");
    }

    @Test
    void administrativeWordsAreIgnored() {
        assertThat(RegionResolver.normalize("Province of Milan")).isEqualTo(RegionResolver.normalize("Milan"));
        assertThat(RegionResolver.normalize("Metropolitan City of Rome")).isEqualTo("rome");
        assertThat(RegionResolver.normalize("Bavaria State")).isEqualTo("bavaria");
    }

    @Test
    void differentRegionsStayDifferent() {
        assertThat(RegionResolver.normalize("Lombardy")).isNotEqualTo(RegionResolver.normalize("Liguria"));
    }
}
