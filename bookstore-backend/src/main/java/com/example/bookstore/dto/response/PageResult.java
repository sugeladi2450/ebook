package com.example.bookstore.dto.response;

import java.util.List;

/**
 * 分页结果通用 DTO。
 */
public record PageResult<T>(
        List<T> items,       // 当前页数据
        long totalItems,     // 总条数
        int totalPages,      // 总页数
        int currentPage,     // 当前页
        int pageSize         // 每页条数
) {
}
