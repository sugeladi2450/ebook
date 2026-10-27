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
 * 图书浏览RESTful API
 * 
 * 符合RESTful规范的接口设计：
 * - GET /api/books：获取图书列表（支持分页、分类过滤、关键词搜索）
 * - GET /api/books/{id}：查看单本图书详情
 * 
 * 这些接口是公开的，不需要登录就能访问。
 * 另外加了slow参数用来演示虚拟线程效果。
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
        Thread current = Thread.currentThread();
        return ResponseEntity.ok(Map.of(
                "data", result,
                // 当前处理请求的线程名与线程类型，用来直观验证虚拟线程是否生效
                "thread", current.getName(),
                // true = 虚拟线程（Java 21+）；若关闭 spring.threads.virtual.enabled 会变成 false
                "virtual", current.isVirtual(),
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
