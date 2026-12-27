package com.example.inventory;

import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.web.bind.annotation.*;

@RestController
public record ReadinessController(JdbcTemplate jdbc, StringRedisTemplate redis) {
    @GetMapping("/internal/ready")
    public Map<String,Object> ready() {
        // 真实访问两个依赖，连接异常时由 Spring 返回非 2xx。
        int count = jdbc.queryForObject("SELECT COUNT(*) FROM inventory", Integer.class);
        String reply = redis.execute((RedisCallback<String>) connection -> connection.ping());
        if (!"PONG".equals(reply)) throw new IllegalStateException("Redis not ready");
        return Map.of("inventoryRows", count, "redis", reply);
    }
}
