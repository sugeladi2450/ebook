package com.example.bookstore.service;

import com.example.bookstore.dto.request.CheckoutRequest;
import com.example.bookstore.dto.request.DirectCheckoutRequest;
import com.example.bookstore.dto.response.OrderResponse;

import java.time.LocalDate;
import java.util.List;

/**
 * 订单服务接口：处理购物车结算、直接购买、订单查询等核心交易操作。
 */
public interface OrderService {

    /**
     * 查询指定用户的订单，支持按时间范围和书名进行过滤。
     * @param userId 用户ID
     * @param startDate 订单创建起始日期（含），null 表示不限制
     * @param endDate 订单创建结束日期（含），null 表示不限制
     * @param bookName 书名关键字（模糊匹配），null 表示不限制
     * @return 按创建时间降序排列的订单列表
     */
    List<OrderResponse> getOrders(Long userId, LocalDate startDate, LocalDate endDate, String bookName);

    /**
     * 管理员查询系统中所有用户的订单，支持按时间范围和书名过滤。
     * @param adminId 管理员用户ID（用于权限校验）
     * @param startDate 订单创建起始日期（含），null 表示不限制
     * @param endDate 订单创建结束日期（含），null 表示不限制
     * @param bookName 书名关键字（模糊匹配），null 表示不限制
     * @return 按创建时间降序排列的全部订单列表
     */
    List<OrderResponse> getAdminOrders(Long adminId, LocalDate startDate, LocalDate endDate, String bookName);

    /**
     * 购物车结算：将指定购物车商品转为订单，扣减库存，清空已结算商品。
     * 整个操作在同一个事务中完成，保证数据一致性。
     * @param request 包含用户ID、收货地址ID和可选的购物车商品ID列表
     * @return 生成的新订单
     * @throws com.example.bookstore.exception.EmptyCartException 结算商品为空
     * @throws com.example.bookstore.exception.ForbiddenOperationException 库存不足
     */
    OrderResponse checkout(CheckoutRequest request);

    /**
     * 直接购买：跳过购物车，直接在详情页下单购买单本图书。
     * @param request 包含用户ID、图书ID、购买数量和收货地址ID
     * @return 生成的新订单
     * @throws com.example.bookstore.exception.ForbiddenOperationException 库存不足
     */
    OrderResponse directCheckout(DirectCheckoutRequest request);
}
