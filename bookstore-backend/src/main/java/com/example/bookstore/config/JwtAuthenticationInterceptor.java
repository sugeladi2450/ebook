package com.example.bookstore.config;

import com.example.bookstore.service.auth.JwtTokenProvider;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * 【作业4核心】JWT无状态认证拦截器
 * 
 * 作用：所有请求进来先经过这里，校验Authorization头里的Token是否有效。
 * 无状态设计：服务器不存Session，每次请求都带Token，服务器自己验证签名就行。
 * 
 * 拦截逻辑：
 * 1. 公开接口（登录、注册、图书浏览、Agent接口）直接放行
 * 2. 需要登录的接口：从Authorization头取Bearer Token，验证签名
 * 3. 管理端接口：必须是ADMIN角色才能访问
 * 4. 图书写操作：POST/PUT/DELETE必须是ADMIN角色
 */
@Component
public class JwtAuthenticationInterceptor implements HandlerInterceptor {

    private static final String BEARER_PREFIX = "Bearer ";
    /** 请求属性名：把当前登录用户存在request里，Controller直接拿 */
    public static final String CURRENT_USER_ATTR = "CURRENT_JWT_USER";

    private final JwtTokenProvider jwtTokenProvider;

    public JwtAuthenticationInterceptor(JwtTokenProvider jwtTokenProvider) {
        this.jwtTokenProvider = jwtTokenProvider;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        // 放行 OPTIONS 预检请求（CORS 跨域）
        if ("OPTIONS".equals(request.getMethod())) {
            return true;
        }

        String path = request.getRequestURI();
        String method = request.getMethod();

        // 公开接口：不需要登录
        if (isPublicEndpoint(method, path)) {
            return true;
        }

        String authHeader = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (authHeader == null || !authHeader.startsWith(BEARER_PREFIX)) {
            writeUnauthorized(response, "缺少或格式错误的 Authorization 头，需要 Bearer Token");
            return false;
        }

        String token = authHeader.substring(BEARER_PREFIX.length()).trim();
        if (!jwtTokenProvider.validateToken(token)) {
            writeUnauthorized(response, "Token 无效或已过期");
            return false;
        }

        JwtTokenProvider.JwtUser user = jwtTokenProvider.parseToken(token);
        request.setAttribute(CURRENT_USER_ATTR, user);

        // 管理端接口必须是 ADMIN 角色
        if (path.startsWith("/api/admin/") && !"ADMIN".equals(user.role())) {
            writeForbidden(response, "只有管理员才能访问此接口");
            return false;
        }

        // 图书写操作需要管理员角色
        if (isBookWriteOperation(method, path) && !"ADMIN".equals(user.role())) {
            writeForbidden(response, "只有管理员可以执行此操作");
            return false;
        }

        return true;
    }

    /**
     * 判断是否是公开接口（不需要登录）
     */
    private boolean isPublicEndpoint(String method, String path) {
        // 登录注册接口
        if (path.startsWith("/api/auth/")) {
            return true;
        }
        // 安全公钥接口
        if (path.startsWith("/api/security/")) {
            return true;
        }
        // 客服助手和导购 Agent 接口（公开）
        if (path.startsWith("/api/assistant/") || path.startsWith("/api/shopping-agent/")) {
            return true;
        }
        // 图书浏览：GET 请求是公开的，但管理端接口除外
        if ("GET".equals(method) && path.startsWith("/api/books") && !path.startsWith("/api/books/admin")) {
            return true;
        }
        return false;
    }

    /**
     * 判断是否是图书写操作（需要管理员权限）
     */
    private boolean isBookWriteOperation(String method, String path) {
        if (!path.startsWith("/api/books")) {
            return false;
        }
        return "POST".equals(method) || "PUT".equals(method) || "DELETE".equals(method) || "PATCH".equals(method);
    }

    private void writeUnauthorized(HttpServletResponse response, String message) throws Exception {
        response.setStatus(HttpStatus.UNAUTHORIZED.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        response.getWriter().write("{\"success\":false,\"error\":\"UNAUTHORIZED\",\"message\":\"" + message + "\"}");
    }

    private void writeForbidden(HttpServletResponse response, String message) throws Exception {
        response.setStatus(HttpStatus.FORBIDDEN.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        response.getWriter().write("{\"success\":false,\"error\":\"FORBIDDEN\",\"message\":\"" + message + "\"}");
    }
}
