package com.example.bookstore.controller;

import com.example.bookstore.dto.response.UserPurchaseStatsResponse;
import com.example.bookstore.service.StatisticsService;
import jakarta.validation.constraints.NotNull;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

/**
 * 个人统计控制器：提供用户个人的购书统计接口（购书种类、总本数、总金额）。
 */
@Validated
@RestController
@RequestMapping("/api/v1/statistics")
public class StatisticsController {
    private final StatisticsService statisticsService;

    public StatisticsController(StatisticsService statisticsService) {
        this.statisticsService = statisticsService;
    }

    @GetMapping("/me")
    public ResponseEntity<UserPurchaseStatsResponse> getUserPurchaseStats(
            @RequestParam @NotNull Long userId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate
    ) {
        return ResponseEntity.ok(statisticsService.getUserPurchaseStats(userId, startDate, endDate));
    }
}

