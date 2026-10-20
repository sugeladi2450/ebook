package com.example.bookstore.controller;

import com.example.bookstore.config.JwtAuthenticationInterceptor;
import com.example.bookstore.dto.response.BookResponse;
import com.example.bookstore.service.BookService;
import com.example.bookstore.service.auth.JwtTokenProvider;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/secure/books")
public class SecureBookController {
    private final BookService bookService;

    public SecureBookController(BookService bookService) {
        this.bookService = bookService;
    }

    @GetMapping
    public ResponseEntity<Map<String, Object>> listBooks(HttpServletRequest request) throws InterruptedException {
        simulateSlowQuery();
        JwtTokenProvider.JwtUser user = currentUser(request);
        List<BookResponse> books = bookService.getAllBooks();
        return ResponseEntity.ok(Map.of(
                "books", books,
                "total", books.size(),
                "currentUser", user.username(),
                "thread", Thread.currentThread().getName()
        ));
    }

    @GetMapping("/{id}")
    public ResponseEntity<Map<String, Object>> getBookById(@PathVariable Long id, HttpServletRequest request) throws InterruptedException {
        simulateSlowQuery();
        JwtTokenProvider.JwtUser user = currentUser(request);
        BookResponse book = bookService.getBookById(id);
        return ResponseEntity.ok(Map.of(
                "book", book,
                "currentUser", user.username(),
                "thread", Thread.currentThread().getName()
        ));
    }

    private JwtTokenProvider.JwtUser currentUser(HttpServletRequest request) {
        return (JwtTokenProvider.JwtUser) request.getAttribute(
                JwtAuthenticationInterceptor.CURRENT_USER_ATTR
        );
    }

    private void simulateSlowQuery() throws InterruptedException {
        Thread.sleep(300);
    }
}
