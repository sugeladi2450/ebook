package com.example.bookstore.service;

import com.example.bookstore.dto.response.BookSalesStatResponse;
import com.example.bookstore.dto.response.UserConsumptionStatResponse;
import com.example.bookstore.dto.response.UserPurchaseStatsResponse;

import java.time.LocalDate;
import java.util.List;

/**
 * 统计服务接口：提供图书销量排行、用户消费排行和个人购书统计功能。
 */
public interface StatisticsService {

    /**
     * 统计指定时间范围内各图书的销量，按销量降序排列，形成热销榜。
     * @param adminId 管理员用户ID（用于权限校验）
     * @param startDate 统计起始日期（含），null 表示不限
     * @param endDate 统计结束日期（含），null 表示不限
     * @return 按销量降序排列的图书销售统计列表
     */
    List<BookSalesStatResponse> getBookSalesRanking(Long adminId, LocalDate startDate, LocalDate endDate);

    /**
     * 统计指定时间范围内每个用户的累计消费情况，按购书总金额降序排列，形成消费榜。
     * @param adminId 管理员用户ID（用于权限校验）
     * @param startDate 统计起始日期（含），null 表示不限
     * @param endDate 统计结束日期（含），null 表示不限
     * @return 按消费总额降序排列的用户消费统计列表
     */
    List<UserConsumptionStatResponse> getUserConsumptionRanking(Long adminId, LocalDate startDate, LocalDate endDate);

    /**
     * 统计指定用户在指定时间范围内的购书情况，包括每种书的购买数量和金额汇总。
     * @param userId 用户ID
     * @param startDate 统计起始日期（含），null 表示不限
     * @param endDate 统计结束日期（含），null 表示不限
     * @return 用户购书统计（含明细列表、总本数、总金额）
     */
    UserPurchaseStatsResponse getUserPurchaseStats(Long userId, LocalDate startDate, LocalDate endDate);
}

