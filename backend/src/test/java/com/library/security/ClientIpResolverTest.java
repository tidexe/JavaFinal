package com.library.security;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ClientIpResolverTest {

    @Test
    void prefersFirstForwardedForHop() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("127.0.0.1");
        request.addHeader("X-Forwarded-For", " 203.0.113.9 , 10.0.0.1");

        assertEquals("203.0.113.9", ClientIpResolver.resolve(request));
    }

    @Test
    void fallsBackToRemoteAddressWhenHeaderMissingOrBlank() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("192.0.2.5");
        assertEquals("192.0.2.5", ClientIpResolver.resolve(request));

        request.addHeader("X-Forwarded-For", "   ");
        assertEquals("192.0.2.5", ClientIpResolver.resolve(request));
    }
}
