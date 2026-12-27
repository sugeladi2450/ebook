package com.example.bookstore.config;

import com.example.bookstore.service.auth.JwtTokenProvider;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

@Component
public class JwtAuthenticationInterceptor implements HandlerInterceptor {

    private static final String BEARER_PREFIX = "Bearer ";
    // 把当前登录用户存在请求属性里，Controller直接从request拿，不用再解析Token
    public static final String CURRENT_USER_ATTR = "CURRENT_JWT_USER";

    private final JwtTokenProvider jwtTokenProvider;

    public JwtAuthenticationInterceptor(JwtTokenProvider jwtTokenProvider) {
        this.jwtTokenProvider = jwtTokenProvider;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        // 跨域预检请求直接放行，不然OPTIONS请求会被拦截
        if ("OPTIONS".equals(request.getMethod())) {
            return true;
        }

        // 用getServletPath()自动去掉context-path前缀，上云加路径前缀时不会鉴权错乱
        String path = request.getServletPath();
        String method = request.getMethod();

        // 公开接口不需要登录，直接放行
        if (isPublicEndpoint(method, path)) {
            return true;
        }

        // 取请求头里的Authorization字段，格式不对直接返回401
        String authHeader = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (authHeader == null || !authHeader.startsWith(BEARER_PREFIX)) {
            writeUnauthorized(response, "缺少或格式错误的 Authorization 头，需要 Bearer Token");
            return false;
        }

        // 去掉Bearer前缀拿到纯Token字符串，校验签名和有效期
        String token = authHeader.substring(BEARER_PREFIX.length()).trim();
        if (!jwtTokenProvider.validateToken(token)) {
            writeUnauthorized(response, "Token 无效或已过期");
            return false;
        }

        // 解析Token拿到用户信息，存到请求上下文里
        JwtTokenProvider.JwtUser user = jwtTokenProvider.parseToken(token);
        request.setAttribute(CURRENT_USER_ATTR, user);

        // 管理端路径必须是ADMIN角色，普通用户访问返回403
        if (isAdminEndpoint(path) && !"ADMIN".equals(user.role())) {
            writeForbidden(response, "只有管理员才能访问此接口");
            return false;
        }

        // 图书写操作（新增/修改/删除）也必须是ADMIN角色
        if (isBookWriteOperation(method, path) && !"ADMIN".equals(user.role())) {
            writeForbidden(response, "只有管理员可以执行此操作");
            return false;
        }

        // 所有校验通过，放行请求
        return true;
    }

    // 判断哪些接口是公开的，不需要登录就能访问
    private boolean isPublicEndpoint(String method, String path) {
        // 登录注册接口公开
        if (path.startsWith("/api/auth/")) {
            return true;
        }
        // 安全公钥接口公开
        if (path.startsWith("/api/security/")) {
            return true;
        }
        // AI助手和导购Agent接口公开
        if (path.startsWith("/api/assistant/") || path.startsWith("/api/shopping-agent/")) {
            return true;
        }
        // 公开图书浏览是GET请求，管理端书单除外
        if ("GET".equals(method) && path.startsWith("/api/reviews/")) return true;
        if ("GET".equals(method) && path.startsWith("/api/books") && !path.startsWith("/api/books/admin")) {
            return true;
        }
        return false;
    }

    // 判断哪些是管理端接口，必须ADMIN角色才能访问
    private boolean isAdminEndpoint(String path) {
        return path.startsWith("/api/admin/")
                || path.startsWith("/api/books/admin");
    }

    // 判断是不是图书写操作，这类接口需要管理员权限
    private boolean isBookWriteOperation(String method, String path) {
        if (!path.startsWith("/api/books")) {
            return false;
        }
        return "POST".equals(method) || "PUT".equals(method) || "DELETE".equals(method) || "PATCH".equals(method);
    }

    // 401未授权的统一返回格式
    private void writeUnauthorized(HttpServletResponse response, String message) throws Exception {
        response.setStatus(HttpStatus.UNAUTHORIZED.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        response.getWriter().write("{\"success\":false,\"error\":\"UNAUTHORIZED\",\"message\":\"" + message + "\"}");
    }

    // 403无权限的统一返回格式
    private void writeForbidden(HttpServletResponse response, String message) throws Exception {
        response.setStatus(HttpStatus.FORBIDDEN.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        response.getWriter().write("{\"success\":false,\"error\":\"FORBIDDEN\",\"message\":\"" + message + "\"}");
    }
}
