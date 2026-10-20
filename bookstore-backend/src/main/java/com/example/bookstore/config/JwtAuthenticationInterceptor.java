package com.example.bookstore.config;

import com.example.bookstore.service.auth.JwtTokenProvider;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

@Component
public class JwtAuthenticationInterceptor implements HandlerInterceptor {
    private static final String BEARER_PREFIX = "Bearer ";
    public static final String CURRENT_USER_ATTR = "CURRENT_JWT_USER";

    private final JwtTokenProvider jwtTokenProvider;

    public JwtAuthenticationInterceptor(JwtTokenProvider jwtTokenProvider) {
        this.jwtTokenProvider = jwtTokenProvider;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        String authHeader = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (authHeader == null || !authHeader.startsWith(BEARER_PREFIX)) {
            writeUnauthorized(response, "缺少或格式错误的 Authorization 头，需要 Bearer Token");
            return false;
        }

        String token = authHeader.substring(BEARER_PREFIX.length()).trim();
        if (!jwtTokenProvider.validateToken(token)) {
            writeUnauthorized(response, "Token 无效或已过期");
            return false;
        }

        JwtTokenProvider.JwtUser user = jwtTokenProvider.parseToken(token);
        request.setAttribute(CURRENT_USER_ATTR, user);
        return true;
    }

    private void writeUnauthorized(HttpServletResponse response, String message) throws Exception {
        response.setStatus(HttpStatus.UNAUTHORIZED.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        response.getWriter().write("{\"success\":false,\"error\":\"UNAUTHORIZED\",\"message\":\"" + message + "\"}");
    }
}
