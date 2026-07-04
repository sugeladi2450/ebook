package com.example.bookstore.service;

import com.example.bookstore.dto.request.ShippingAddressRequest;
import com.example.bookstore.dto.response.ShippingAddressResponse;

import java.util.List;

/**
 * 收货地址服务接口：管理用户的收货地址，支持增删改查。
 */
public interface ShippingAddressService {

    /**
     * 获取用户的所有收货地址，默认地址排在最前。
     * @param userId 用户ID
     * @return 地址列表
     */
    List<ShippingAddressResponse> getAddresses(Long userId);

    /**
     * 新增收货地址。如果用户尚无地址，自动设为默认地址。
     * @param userId 用户ID
     * @param request 地址信息（收件人、电话、省市区、详细地址等）
     * @return 创建后的地址信息
     */
    ShippingAddressResponse createAddress(Long userId, ShippingAddressRequest request);

    /**
     * 更新已有收货地址。会校验地址是否属于当前用户。
     * @param userId 用户ID
     * @param addressId 地址ID
     * @param request 新的地址信息
     * @return 更新后的地址信息
     */
    ShippingAddressResponse updateAddress(Long userId, Long addressId, ShippingAddressRequest request);

    /**
     * 删除收货地址。如果删除的是默认地址，自动将另一个地址设为默认。
     * @param userId 用户ID
     * @param addressId 要删除的地址ID
     */
    void deleteAddress(Long userId, Long addressId);
}
