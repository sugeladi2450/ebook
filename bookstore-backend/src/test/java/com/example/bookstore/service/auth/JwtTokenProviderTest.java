package com.example.bookstore.service.auth;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class JwtTokenProviderTest {
    private final JwtTokenProvider provider = new JwtTokenProvider("test-secret-key-for-unit-test-2026-1234567890", 86400000);

    @Test
    void shouldGenerateAndValidateToken() {
        String token = provider.generateToken(1L, "testuser", "CUSTOMER");
        assertThat(token).isNotBlank();
        assertThat(provider.validateToken(token)).isTrue();
    }

    @Test
    void shouldParseUserIdAndUsername() {
        String token = provider.generateToken(42L, "zhangsan", "CUSTOMER");
        JwtTokenProvider.JwtUser user = provider.parseToken(token);
        assertThat(user.userId()).isEqualTo(42L);
        assertThat(user.username()).isEqualTo("zhangsan");
        assertThat(user.role()).isEqualTo("CUSTOMER");
    }

    @Test
    void shouldRejectTamperedToken() {
        String token = provider.generateToken(1L, "user", "CUSTOMER");
        String tampered = token + "tampered";
        assertThat(provider.validateToken(tampered)).isFalse();
    }

    @Test
    void shouldRejectTokenFromDifferentSecret() {
        JwtTokenProvider otherProvider = new JwtTokenProvider("different-secret-key-9876543210-abcdefg", 86400000);
        String token = otherProvider.generateToken(1L, "user", "CUSTOMER");
        assertThat(provider.validateToken(token)).isFalse();
    }
}
