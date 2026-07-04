package com.example.bookstore.service;

import com.example.bookstore.dto.request.AddCartItemRequest;
import com.example.bookstore.dto.response.CartItemResponse;

import java.util.List;

/**
 * 购物车服务接口：管理用户的购物车商品，支持添加、查询和移除操作。
 */
public interface CartService {

    /**
     * 获取指定用户购物车中的所有商品。
     * @param userId 用户ID
     * @return 购物车商品列表（含图书详情和小计金额）
     */
    List<CartItemResponse> getCartItems(Long userId);

    /**
     * 向购物车添加商品。如果同一本书已在购物车中，则累加数量而非新增记录。
     * @param request 包含用户ID、图书ID和数量
     * @return 添加后的购物车商品信息
     */
    CartItemResponse addCartItem(AddCartItemRequest request);

    /**
     * 从购物车移除指定商品。会校验该商品是否属于当前用户。
     * @param userId 用户ID
     * @param cartItemId 要移除的购物车条目ID
     */
    void removeCartItem(Long userId, Long cartItemId);
}
