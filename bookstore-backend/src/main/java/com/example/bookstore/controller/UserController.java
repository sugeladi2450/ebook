package com.example.bookstore.controller;

import com.example.bookstore.config.JwtAuthenticationInterceptor;
import com.example.bookstore.dto.request.ChangePasswordRequest;
import com.example.bookstore.dto.request.LoginRequest;
import com.example.bookstore.dto.request.RegisterUserRequest;
import com.example.bookstore.dto.request.UpdateUserProfileRequest;
import com.example.bookstore.dto.response.UserResponse;
import com.example.bookstore.exception.ForbiddenOperationException;
import com.example.bookstore.service.UserService;
import com.example.bookstore.service.auth.JwtTokenProvider;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 用户控制器：处理用户注册、登录、个人信息修改和密码修改请求。
 * 普通用户只能修改自己的资料，管理员可以修改任何人。
 */
@RestController
@RequestMapping("/api/users")
public class UserController {
    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    @PostMapping("/register")
    public ResponseEntity<UserResponse> register(@Valid @RequestBody RegisterUserRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(userService.register(request));
    }

    @PostMapping("/login")
    public ResponseEntity<UserResponse> login(@Valid @RequestBody LoginRequest request) {
        return ResponseEntity.ok(userService.login(request));
    }

    @PutMapping("/{id}")
    public ResponseEntity<UserResponse> updateProfile(
            @PathVariable Long id,
            @Valid @RequestBody UpdateUserProfileRequest request,
            HttpServletRequest httpRequest
    ) {
        checkOwnership(id, httpRequest);
        return ResponseEntity.ok(userService.updateProfile(id, request));
    }

    @PutMapping("/{id}/password")
    public ResponseEntity<Void> changePassword(
            @PathVariable Long id,
            @Valid @RequestBody ChangePasswordRequest request,
            HttpServletRequest httpRequest
    ) {
        checkOwnership(id, httpRequest);
        userService.changePassword(id, request);
        return ResponseEntity.noContent().build();
    }

    /**
     * 校验当前用户是否有权操作目标用户：
     * 普通用户只能操作自己，管理员可以操作任何人。
     */
    private void checkOwnership(Long targetUserId, HttpServletRequest request) {
        JwtTokenProvider.JwtUser currentUser =
                (JwtTokenProvider.JwtUser) request.getAttribute(JwtAuthenticationInterceptor.CURRENT_USER_ATTR);
        if (currentUser == null) {
            throw new ForbiddenOperationException("未登录");
        }
        if (!"ADMIN".equals(currentUser.role()) && !currentUser.userId().equals(targetUserId)) {
            throw new ForbiddenOperationException("只能修改自己的资料");
        }
    }
}
