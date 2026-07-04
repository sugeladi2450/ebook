package com.example.bookstore.controller;

import com.example.bookstore.dto.response.PasswordPublicKeyResponse;
import com.example.bookstore.service.PasswordCipherService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 安全控制器：提供 RSA 公钥，供前端加密敏感数据（如密码）后传输。
 */
@RestController
@RequestMapping("/api/v1/security")
public class SecurityController {
    private final PasswordCipherService passwordCipherService;

    public SecurityController(PasswordCipherService passwordCipherService) {
        this.passwordCipherService = passwordCipherService;
    }

    @GetMapping("/password-public-key")
    public PasswordPublicKeyResponse getPasswordPublicKey() {
        return new PasswordPublicKeyResponse(passwordCipherService.getPublicKey());
    }
}
