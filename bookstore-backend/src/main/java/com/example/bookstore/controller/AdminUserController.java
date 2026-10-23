package com.example.bookstore.controller;

import com.example.bookstore.dto.response.AdminUserPageResponse;
import com.example.bookstore.dto.response.AdminUserResponse;
import com.example.bookstore.service.AdminUserService;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 管理员用户管理控制器：分页查看用户列表，禁用或解禁用户账号。
 * 权限由 JWT 拦截器校验，必须是 ADMIN 角色才能访问。
 */
@Validated
@RestController
@RequestMapping("/api/admin/users")
public class AdminUserController {
    private final AdminUserService adminUserService;

    public AdminUserController(AdminUserService adminUserService) {
        this.adminUserService = adminUserService;
    }

    @GetMapping
    public ResponseEntity<AdminUserPageResponse> getUsers(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size
    ) {
        return ResponseEntity.ok(adminUserService.getUsers(page, size));
    }

    @PutMapping("/{userId}/disable")
    public ResponseEntity<AdminUserResponse> disableUser(@PathVariable Long userId) {
        return ResponseEntity.ok(adminUserService.disableUser(userId));
    }

    @PutMapping("/{userId}/enable")
    public ResponseEntity<AdminUserResponse> enableUser(@PathVariable Long userId) {
        return ResponseEntity.ok(adminUserService.enableUser(userId));
    }
}
