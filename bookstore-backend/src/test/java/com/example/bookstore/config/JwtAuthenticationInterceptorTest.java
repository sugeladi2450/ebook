package com.example.bookstore.config;

import com.example.bookstore.service.auth.JwtTokenProvider;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.io.PrintWriter;
import java.io.StringWriter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class JwtAuthenticationInterceptorTest {
    @Mock
    private HttpServletRequest request;
    @Mock
    private HttpServletResponse response;

    private JwtTokenProvider tokenProvider;
    private JwtAuthenticationInterceptor interceptor;
    private StringWriter responseWriter;

    @BeforeEach
    void setUp() throws Exception {
        tokenProvider = new JwtTokenProvider("test-secret-key-for-interceptor-test-1234567890", 86400000);
        interceptor = new JwtAuthenticationInterceptor(tokenProvider);
        responseWriter = new StringWriter();
        when(response.getWriter()).thenReturn(new PrintWriter(responseWriter));
        // 默认mock请求路径和方法，避免空指针
        // 用需要登录的路径测试，这样不带token才会被拒绝
        when(request.getServletPath()).thenReturn("/api/orders");
        when(request.getMethod()).thenReturn("GET");
    }

    @Test
    void shouldRejectRequestWithoutAuthHeader() throws Exception {
        when(request.getHeader("Authorization")).thenReturn(null);

        boolean result = interceptor.preHandle(request, response, new Object());

        assertThat(result).isFalse();
        org.mockito.Mockito.verify(response).setStatus(401);
    }

    @Test
    void shouldRejectRequestWithNonBearerHeader() throws Exception {
        when(request.getHeader("Authorization")).thenReturn("Basic abc123");

        boolean result = interceptor.preHandle(request, response, new Object());

        assertThat(result).isFalse();
        org.mockito.Mockito.verify(response).setStatus(401);
    }

    @Test
    void shouldRejectRequestWithInvalidToken() throws Exception {
        when(request.getHeader("Authorization")).thenReturn("Bearer invalid-token-xxx");

        boolean result = interceptor.preHandle(request, response, new Object());

        assertThat(result).isFalse();
        org.mockito.Mockito.verify(response).setStatus(401);
    }

    @Test
    void shouldPassRequestWithValidToken() throws Exception {
        String token = tokenProvider.generateToken(1L, "testuser", "CUSTOMER");
        when(request.getHeader("Authorization")).thenReturn("Bearer " + token);

        boolean result = interceptor.preHandle(request, response, new Object());

        assertThat(result).isTrue();
        org.mockito.Mockito.verify(request).setAttribute(
                JwtAuthenticationInterceptor.CURRENT_USER_ATTR,
                new JwtTokenProvider.JwtUser(1L, "testuser", "CUSTOMER")
        );
    }

    @Test
    void shouldRejectCustomerAccessToAdminEndpoint() throws Exception {
        // 普通顾客带有效token
        String token = tokenProvider.generateToken(1L, "testuser", "CUSTOMER");
        when(request.getHeader("Authorization")).thenReturn("Bearer " + token);
        // 请求管理端接口
        when(request.getServletPath()).thenReturn("/api/admin/users");

        boolean result = interceptor.preHandle(request, response, new Object());

        assertThat(result).isFalse();
        org.mockito.Mockito.verify(response).setStatus(403);
    }
}
