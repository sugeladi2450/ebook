package com.example.bookstore.service;

import com.example.bookstore.dto.response.BookResponse;
import com.example.bookstore.dto.response.PageResult;

import java.util.List;

/**
 * 图书服务接口：提供面向所有用户（顾客和管理员）的图书浏览功能。
 */
public interface BookService {

    /**
     * 获取数据库中所有图书，按 ID 升序排列。
     * @return 全部图书列表
     */
    List<BookResponse> getAllBooks();

    /**
     * 分页获取书目列表（支持分类过滤和关键词搜索）
     * @param page 页码，从 1 开始
     * @param size 每页条数
     * @param category 分类过滤
     * @param keyword 关键词搜索
     * @return 分页结果
     */
    PageResult<BookResponse> getBooksPaged(int page, int size, String category, String keyword);

    /**
     * 根据 ID 获取单本图书的详细信息。
     * @param id 图书ID
     * @return 图书详情（含封面、作者、简介、定价、库存、出版社等）
     * @throws com.example.bookstore.exception.ResourceNotFoundException 图书不存在
     */
    BookResponse getBookById(Long id);
}
