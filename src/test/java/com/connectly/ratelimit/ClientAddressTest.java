package com.connectly.ratelimit;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.assertj.core.api.Assertions.assertThat;

class ClientAddressTest {

    @Test
    void usesTheSocketAddressAndIgnoresForwardHeadersUnlessTrusted() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("203.0.113.9");
        request.addHeader("X-Forwarded-For", "198.51.100.1");

        assertThat(ClientAddress.of(request, false)).isEqualTo("203.0.113.9");
    }

    @Test
    void whenTrustedTheFirstForwardedAddressIsTheClient() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("10.0.0.1");
        request.addHeader("X-Forwarded-For", " 198.51.100.1 , 10.0.0.2");

        assertThat(ClientAddress.of(request, true)).isEqualTo("198.51.100.1");
    }

    @Test
    void trustingForwardHeadersFallsBackToTheSocketWhenThereIsNone() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("10.0.0.1");

        assertThat(ClientAddress.of(request, true)).isEqualTo("10.0.0.1");
    }
}
