package com.example.bookstore.controller;

import com.example.bookstore.dto.response.BookResponse;
import com.example.bookstore.dto.response.PageResult;
import com.example.bookstore.service.BookService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 图书浏览控制器：提供面向所有用户的图书列表和详情查询接口。
 */
@RestController
@RequestMapping("/api")
public class BookController {

    private final BookService bookService;

    public BookController(BookService bookService) {
        this.bookService = bookService;
    }

    /**
     * 获取书目列表（支持分页和分类过滤）
     * @param page 页码，从 1 开始
     * @param size 每页条数
     * @param category 分类过滤
     * @param keyword 关键词搜索
     * @param slow 是否模拟慢速数据库查询（演示虚拟线程用）
     */
    @GetMapping("/books")
    public ResponseEntity<Map<String, Object>> getBooks(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "false") boolean slow
    ) throws InterruptedException {
        // 演示虚拟线程：模拟慢速数据库查询
        if (slow) {
            Thread.sleep(300);
        }
        PageResult<BookResponse> result = bookService.getBooksPaged(page, size, category, keyword);
        return ResponseEntity.ok(Map.of(
                "data", result,
                "thread", Thread.currentThread().getName(),
                "slow", slow
        ));
    }

    /**
     * 查看单本书详情
     */
    @GetMapping("/books/{id}")
    public ResponseEntity<BookResponse> getBookById(@PathVariable Long id) {
        return ResponseEntity.ok(bookService.getBookById(id));
    }
}
