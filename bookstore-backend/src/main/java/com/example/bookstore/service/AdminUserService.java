package com.example.bookstore.service;

import com.example.bookstore.dto.response.AdminUserPageResponse;
import com.example.bookstore.dto.response.AdminUserResponse;

/**
 * 管理员用户管理服务接口：管理用户账号状态，仅限管理员操作。
 */
public interface AdminUserService {

    /**
     * 分页获取所有用户列表。
     * @param adminId 管理员用户ID（用于权限校验）
     * @param page 页码（从0开始）
     * @param size 每页大小（限制在 1~100）
     * @return 分页用户数据
     */
    AdminUserPageResponse getUsers(Long adminId, int page, int size);

    /**
     * 禁用指定用户。被禁用的用户将无法登录系统。仅能操作普通顾客，不能禁用管理员。
     * @param adminId 管理员用户ID
     * @param userId 要禁用的用户ID
     * @return 更新后的用户信息
     * @throws com.example.bookstore.exception.ForbiddenOperationException 试图禁用管理员账号
     */
    AdminUserResponse disableUser(Long adminId, Long userId);

    /**
     * 解禁指定用户，恢复其登录权限。仅能操作普通顾客。
     * @param adminId 管理员用户ID
     * @param userId 要解禁的用户ID
     * @return 更新后的用户信息
     */
    AdminUserResponse enableUser(Long adminId, Long userId);
}
