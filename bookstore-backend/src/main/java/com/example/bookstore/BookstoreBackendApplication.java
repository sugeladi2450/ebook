package com.example.bookstore;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 电子书店后端应用启动类。
 * 基于 Spring Boot 3.2 + JPA + MySQL 构建，提供 RESTful API。
 */
@org.springframework.scheduling.annotation.EnableScheduling
@SpringBootApplication
public class BookstoreBackendApplication {
    public static void main(String[] args) {
        SpringApplication.run(BookstoreBackendApplication.class, args);
    }
}
