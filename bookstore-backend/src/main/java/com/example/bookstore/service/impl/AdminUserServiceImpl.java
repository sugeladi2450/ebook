package com.example.bookstore.service.impl;

import com.example.bookstore.dto.response.AdminUserPageResponse;
import com.example.bookstore.dto.response.AdminUserResponse;
import com.example.bookstore.entity.User;
import com.example.bookstore.exception.ForbiddenOperationException;
import com.example.bookstore.exception.ResourceNotFoundException;
import com.example.bookstore.repository.UserRepository;
import com.example.bookstore.service.AdminUserService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 管理员用户管理服务实现：分页查看用户列表、禁用/解禁用户账号。
 * 权限由 JWT 拦截器统一校验，Service 层不再做 adminId 校验。
 * 只能操作普通顾客，不能禁用或解禁其他管理员账号。
 */
@Service
public class AdminUserServiceImpl implements AdminUserService {
    private static final String ROLE_CUSTOMER = "CUSTOMER";
    private static final String STATUS_ACTIVE = "ACTIVE";
    private static final String STATUS_DISABLED = "DISABLED";

    private final UserRepository userRepository;

    public AdminUserServiceImpl(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public AdminUserPageResponse getUsers(int page, int size) {
        Pageable pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100));
        Page<User> users = userRepository.findAllByOrderByIdAsc(pageable);
        return new AdminUserPageResponse(
                users.getContent().stream().map(AdminUserResponse::from).toList(),
                users.getNumber(),
                users.getSize(),
                users.getTotalElements(),
                users.getTotalPages()
        );
    }

    @Override
    @Transactional
    public AdminUserResponse disableUser(Long userId) {
        User user = ensureCustomer(userId);
        user.setStatus(STATUS_DISABLED);
        return AdminUserResponse.from(userRepository.save(user));
    }

    @Override
    @Transactional
    public AdminUserResponse enableUser(Long userId) {
        User user = ensureCustomer(userId);
        user.setStatus(STATUS_ACTIVE);
        return AdminUserResponse.from(userRepository.save(user));
    }

    private User ensureCustomer(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User", userId));
        if (!ROLE_CUSTOMER.equals(user.getRole())) {
            throw new ForbiddenOperationException("只能禁用或解禁普通顾客");
        }
        return user;
    }
}
