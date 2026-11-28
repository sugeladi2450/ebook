package com.example.bookstore.book.cache;

import com.example.bookstore.dto.response.BookResponse;
import com.example.bookstore.exception.ResourceNotFoundException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Supplier;

@Component
@ConditionalOnProperty(name="coursework.enabled",havingValue="true")
public class BookDetailCache {
    private final StringRedisTemplate redis; private final ObjectMapper mapper;
    // 用短期空值标记记录不存在的图书，避免同一不存在的 ID 反复查库。
    private static final String NULL="__NULL__";
    // 在 Redis 中原子校验持锁 token 并释放锁，防止误删后续请求的锁。
    private static final DefaultRedisScript<Long> UNLOCK=new DefaultRedisScript<>(
        "if redis.call('get',KEYS[1]) == ARGV[1] then return redis.call('del',KEYS[1]) else return 0 end",Long.class);
    public BookDetailCache(StringRedisTemplate redis,ObjectMapper mapper) {this.redis=redis;this.mapper=mapper;}
    // Cache-Aside 读取入口。先查缓存，未命中时由拿到锁的请求负责回源。
    public BookResponse get(Long id,Supplier<BookResponse> loader) {
        String version=redis.opsForValue().get("book:version");
        String key="book:detail:"+(version==null?"0":version)+":"+id;
        // 同一缓存键共用一把锁，每次竞争使用独立 token。
        String lock=key+":lock",token=UUID.randomUUID().toString();
        // Bounded waiting prevents database stampedes even if the lock holder fails.
        for(int attempt=0;attempt<100;attempt++) {
            String cached=redis.opsForValue().get(key);
            if(cached!=null) return decode(cached,id);
            // 通过 SET NX 语义抢锁，并在同一次操作中设置 10 秒租约。
            if(Boolean.TRUE.equals(redis.opsForValue().setIfAbsent(lock,token,Duration.ofSeconds(10)))) {
                try {
                    // 拿到锁后再查一次缓存，避免重复加载已被其他请求写入的数据。
                    cached=redis.opsForValue().get(key); if(cached!=null) return decode(cached,id);
                    try {
                        // 回源读取图书详情，把结果写入 Redis，并为正常值设置随机过期时间。
                        BookResponse value=loader.get();
                        redis.opsForValue().set(key,mapper.writeValueAsString(value),Duration.ofSeconds(300+ThreadLocalRandom.current().nextInt(120)));
                        redis.opsForValue().increment("book:metrics:dbLoads"); return value;
                    // 图书不存在时同样写入缓存，但空值标记使用更短的过期时间。
                    } catch(ResourceNotFoundException e) {
                        redis.opsForValue().set(key,NULL,Duration.ofSeconds(30+ThreadLocalRandom.current().nextInt(15)));
                        redis.opsForValue().increment("book:metrics:dbLoads"); throw e;
                    } catch(com.fasterxml.jackson.core.JsonProcessingException e) {throw new IllegalStateException(e);}
                // 无论加载成功或发生异常，都按当前 token 尝试释放锁。
                } finally {redis.execute(UNLOCK,List.of(lock),token);}
            }
            // 未拿到锁时短暂等待再查缓存，重试耗尽后返回 503。
            try {Thread.sleep(25);} catch(InterruptedException e) {Thread.currentThread().interrupt();throw new IllegalStateException(e);}
        }
        throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,"Cache rebuild busy; retry shortly");
    }
    // 命中空值标记时按图书不存在处理，由异常处理器返回 404。
    private BookResponse decode(String json,Long id) {
        if(NULL.equals(json)) throw new ResourceNotFoundException("Book",id);
        try {return mapper.readValue(json,BookResponse.class);} catch(Exception e) {throw new IllegalStateException(e);}
    }
    // 提升缓存版本后，新请求使用新键，旧缓存由 TTL 清理。
    public void invalidate() {redis.opsForValue().increment("book:version");}
}
