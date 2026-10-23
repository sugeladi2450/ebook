package com.example.bookstore.controller;

import com.example.bookstore.dto.request.AdminBookRequest;
import com.example.bookstore.dto.request.UpdateStockRequest;
import com.example.bookstore.dto.response.BookResponse;
import com.example.bookstore.service.AdminBookService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 管理员图书管理控制器：提供图书的增删改查接口，仅限管理员操作。
 * 权限由 JWT 拦截器校验，不再接受客户端传入的 adminId。
 */
@Validated
@RestController
@RequestMapping("/api/books")
public class AdminBookController {

    private final AdminBookService adminBookService;

    public AdminBookController(AdminBookService adminBookService) {
        this.adminBookService = adminBookService;
    }

    /**
     * 获取所有图书（管理员用）
     */
    @GetMapping("/admin")
    public ResponseEntity<List<BookResponse>> getBooks(
            @RequestParam(required = false) String keyword
    ) {
        return ResponseEntity.ok(adminBookService.getBooks(keyword));
    }

    /**
     * 添加新书
     */
    @PostMapping
    public ResponseEntity<BookResponse> createBook(
            @Valid @RequestBody AdminBookRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(adminBookService.createBook(request));
    }

    /**
     * 更新图书信息
     */
    @PutMapping("/{bookId}")
    public ResponseEntity<BookResponse> updateBook(
            @PathVariable Long bookId,
            @Valid @RequestBody AdminBookRequest request
    ) {
        return ResponseEntity.ok(adminBookService.updateBook(bookId, request));
    }

    /**
     * 删除图书
     */
    @DeleteMapping("/{bookId}")
    public ResponseEntity<Void> deleteBook(@PathVariable Long bookId) {
        adminBookService.deleteBook(bookId);
        return ResponseEntity.noContent().build();
    }

    /**
     * 更新库存
     */
    @PatchMapping("/{bookId}/stock")
    public ResponseEntity<BookResponse> updateStock(
            @PathVariable Long bookId,
            @Valid @RequestBody UpdateStockRequest request
    ) {
        return ResponseEntity.ok(adminBookService.updateStock(bookId, request.stock()));
    }
}
