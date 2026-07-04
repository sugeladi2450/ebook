package com.example.bookstore.service;

import com.example.bookstore.dto.request.ChangePasswordRequest;
import com.example.bookstore.dto.request.LoginRequest;
import com.example.bookstore.dto.request.RegisterUserRequest;
import com.example.bookstore.dto.request.UpdateUserProfileRequest;
import com.example.bookstore.dto.response.UserResponse;

/**
 * 用户服务接口：处理用户注册、登录、个人信息管理和密码修改等核心用户操作。
 */
public interface UserService {

    /**
     * 注册新用户。校验用户名唯一性、两次密码一致性、邮箱格式，默认角色为 CUSTOMER。
     * @param request 包含用户名、密码、确认密码、邮箱等注册信息
     * @return 注册成功的用户信息
     * @throws com.example.bookstore.exception.DuplicateUsernameException 用户名已存在
     * @throws com.example.bookstore.exception.PasswordChangeException 两次密码不一致
     */
    UserResponse register(RegisterUserRequest request);

    /**
     * 用户登录。支持用户名、邮箱或手机号作为账号，验证密码和账号状态。
     * @param request 包含账号和密码
     * @return 登录成功的用户信息（含角色和状态）
     * @throws com.example.bookstore.exception.InvalidCredentialsException 账号或密码错误
     * @throws com.example.bookstore.exception.AccountDisabledException 账号已被禁用
     */
    UserResponse login(LoginRequest request);

    /**
     * 更新用户个人资料（昵称、手机号、邮箱等），自动校验用户名和联系方式唯一性。
     * @param userId 要更新的用户ID
     * @param request 新的个人资料
     * @return 更新后的用户信息
     */
    UserResponse updateProfile(Long userId, UpdateUserProfileRequest request);

    /**
     * 修改用户登录密码。通过 RSA 解密前端传来的加密密码后，校验当前密码并更新为新密码。
     * @param userId 用户ID
     * @param request 包含加密后的当前密码、新密码和确认密码
     */
    void changePassword(Long userId, ChangePasswordRequest request);
}
