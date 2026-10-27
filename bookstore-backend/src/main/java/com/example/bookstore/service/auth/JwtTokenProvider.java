package com.example.bookstore.service.auth;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;

@Service
public class JwtTokenProvider {

    private final SecretKey key;
    private final long expirationMs;

    public JwtTokenProvider(
            @Value("${jwt.secret:}") String secret,
            @Value("${jwt.expiration-ms:86400000}") long expirationMs
    ) {
        // 启动时校验JWT密钥是否配置，没配置直接启动失败，防止裸奔
        if (secret == null || secret.isBlank()) {
            throw new IllegalStateException("jwt.secret 未配置，请设置 JWT_SECRET 环境变量");
        }
        // 用密钥字符串生成HS256签名密钥
        byte[] keyBytes = secret.getBytes(StandardCharsets.UTF_8);
        this.key = Keys.hmacShaKeyFor(keyBytes);
        this.expirationMs = expirationMs;
    }

    // 登录成功后生成Token，把用户ID、角色塞进claim里
    public String generateToken(Long userId, String username, String role) {
        Date now = new Date();
        // 过期时间 = 当前时间 + 配置的有效期
        Date expiry = new Date(now.getTime() + expirationMs);
        return Jwts.builder()
                .subject(username)
                .claim("userId", userId)
                .claim("role", role)
                .issuedAt(now)
                .expiration(expiry)
                .signWith(key)
                .compact();
    }

    // 校验签名并解析Token里的用户信息，签名不对会直接抛异常
    public JwtUser parseToken(String token) {
        Claims claims = Jwts.parser()
                .verifyWith(key)
                .build()
                .parseSignedClaims(token)
                .getPayload();
        Long userId = claims.get("userId", Long.class);
        String username = claims.getSubject();
        String role = claims.get("role", String.class);
        return new JwtUser(userId, username, role);
    }

    // 对外暴露的校验方法，解析失败就返回false
    public boolean validateToken(String token) {
        try {
            parseToken(token);
            return true;
        } catch (JwtException | IllegalArgumentException exception) {
            return false;
        }
    }

    // 从Token里解出来的用户信息，存在请求上下文里用
    public record JwtUser(Long userId, String username, String role) {
    }
}
