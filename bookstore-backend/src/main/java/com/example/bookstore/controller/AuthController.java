package com.example.bookstore.controller;

import com.example.bookstore.dto.request.LoginRequest;
import com.example.bookstore.dto.request.RegisterUserRequest;
import com.example.bookstore.dto.response.UserResponse;
import com.example.bookstore.service.UserService;
import com.example.bookstore.service.auth.JwtTokenProvider;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final UserService userService;
    private final JwtTokenProvider jwtTokenProvider;

    public AuthController(UserService userService, JwtTokenProvider jwtTokenProvider) {
        this.userService = userService;
        this.jwtTokenProvider = jwtTokenProvider;
    }

    @PostMapping("/login")
    public ResponseEntity<Map<String, Object>> login(@Valid @RequestBody LoginRequest request) {
        UserResponse user = userService.login(request);
        String token = jwtTokenProvider.generateToken(user.id(), user.username(), user.role());
        return ResponseEntity.ok(Map.of(
                "token", token,
                "tokenType", "Bearer",
                "user", user
        ));
    }

    @PostMapping("/register")
    public ResponseEntity<Map<String, Object>> register(@Valid @RequestBody RegisterUserRequest request) {
        UserResponse user = userService.register(request);
        String token = jwtTokenProvider.generateToken(user.id(), user.username(), user.role());
        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of(
                "token", token,
                "tokenType", "Bearer",
                "user", user
        ));
    }
}
