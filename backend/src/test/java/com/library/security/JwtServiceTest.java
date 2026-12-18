package com.library.security;

import com.library.entity.SysUser;
import com.library.entity.enums.Role;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JwtServiceTest {

    private static final String SECRET = "0123456789abcdef0123456789abcdef";

    @Test
    void generateAndParseRoundTrip() {
        JwtService service = new JwtService(SECRET, 3600);
        SysUser user = new SysUser();
        user.setId(7L);
        user.setUsername("reader7");
        user.setRole(Role.READER);

        String token = service.generate(user);
        UserPrincipal principal = service.parse(token).orElseThrow();

        assertEquals(7L, principal.id());
        assertEquals("reader7", principal.username());
        assertEquals(Role.READER, principal.role());
        assertEquals(3600, service.getExpirationSeconds());
    }

    @Test
    void rejectsTamperedAndExpiredTokens() {
        JwtService service = new JwtService(SECRET, 3600);
        SysUser user = new SysUser();
        user.setId(1L);
        user.setUsername("admin");
        user.setRole(Role.ADMIN);
        String token = service.generate(user);

        String tampered = token.substring(0, token.length() - 2) + "xx";
        assertFalse(service.parse(tampered).isPresent());
        assertFalse(service.parse("not-a-jwt").isPresent());
        assertFalse(service.parse("").isPresent());

        JwtService expired = new JwtService(SECRET, -10);
        assertTrue(expired.parse(expired.generate(user)).isEmpty());
    }

    @Test
    void rejectsShortSecret() {
        String shortSecret = "x".repeat(16);
        assertThrows(IllegalStateException.class, () -> new JwtService(shortSecret, 3600));
        assertEquals(16, shortSecret.getBytes(StandardCharsets.UTF_8).length);
    }
}
