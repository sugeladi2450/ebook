package com.example.bookstore.service;

import com.example.bookstore.dto.request.AdminBookRequest;
import com.example.bookstore.dto.response.BookResponse;

import java.util.List;

/**
 * 管理员图书管理服务接口：提供图书的增删改查功能，仅限管理员操作。
 * 权限由 JWT 拦截器校验，不再接受客户端传入的 adminId。
 */
public interface AdminBookService {

    /**
     * 获取图书列表，可选按书名关键字搜索。
     * @param keyword 书名关键字，null 或空字符串表示获取全部
     * @return 图书列表（含封面、作者、ISBN、库存、价格等）
     */
    List<BookResponse> getBooks(String keyword);

    /**
     * 添加新图书到数据库。
     * @param request 新图书信息（书名、作者、封面URL、ISBN、库存、价格等）
     * @return 创建后的图书信息
     */
    BookResponse createBook(AdminBookRequest request);

    /**
     * 修改已有图书的各项属性。
     * @param bookId 要修改的图书ID
     * @param request 新的图书信息
     * @return 更新后的图书信息
     */
    BookResponse updateBook(Long bookId, AdminBookRequest request);

    /**
     * 删除图书。若图书被购物车或订单引用，则拒绝删除并给出提示。
     * @param bookId 要删除的图书ID
     * @throws com.example.bookstore.exception.ForbiddenOperationException 图书被引用，不能删除
     */
    void deleteBook(Long bookId);

    /**
     * 更新图书库存
     * @param bookId 图书ID
     * @param stock 新库存
     * @return 更新后的图书信息
     */
    BookResponse updateStock(Long bookId, int stock);
}
