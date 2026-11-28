package com.example.gateway;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.gateway.filter.ratelimit.KeyResolver;
import org.springframework.context.annotation.Bean;
import reactor.core.publisher.Mono;
@SpringBootApplication
public class GatewayApplication {
 public static void main(String[] args) {SpringApplication.run(GatewayApplication.class,args);}
 // A single shared key applies the required 5 req/s budget to the whole detail endpoint.
 // 固定的限流键让所有图书详情请求共享同一令牌桶。
 @Bean KeyResolver detailKey() {return exchange->Mono.just("book-detail-global");}
}
