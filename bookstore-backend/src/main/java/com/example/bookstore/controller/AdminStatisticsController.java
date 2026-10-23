package com.example.bookstore.controller;

import com.example.bookstore.dto.response.BookSalesStatResponse;
import com.example.bookstore.dto.response.UserConsumptionStatResponse;
import com.example.bookstore.service.StatisticsService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

/**
 * 管理员统计控制器：提供图书销量排行和用户消费排行的统计接口。
 * 权限由 JWT 拦截器校验，必须是 ADMIN 角色才能访问。
 */
@Validated
@RestController
@RequestMapping("/api/admin/statistics")
public class AdminStatisticsController {
    private final StatisticsService statisticsService;

    public AdminStatisticsController(StatisticsService statisticsService) {
        this.statisticsService = statisticsService;
    }

    @GetMapping("/books")
    public ResponseEntity<List<BookSalesStatResponse>> getBookSalesRanking(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate
    ) {
        return ResponseEntity.ok(statisticsService.getBookSalesRanking(startDate, endDate));
    }

    @GetMapping("/users")
    public ResponseEntity<List<UserConsumptionStatResponse>> getUserConsumptionRanking(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate
    ) {
        return ResponseEntity.ok(statisticsService.getUserConsumptionRanking(startDate, endDate));
    }
}

