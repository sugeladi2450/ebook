package com.example.bookstore.controller;

import com.example.bookstore.config.JwtAuthenticationInterceptor;
import com.example.bookstore.dto.request.AddCartItemRequest;
import com.example.bookstore.dto.response.CartItemResponse;
import com.example.bookstore.service.CartService;
import com.example.bookstore.service.auth.JwtTokenProvider;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 购物车控制器：处理购物车商品的查询、添加和移除请求。
 * 所有接口的用户ID都从JWT Token里取，不接受前端传userId参数，防止越权访问。
 */
@Validated
@RestController
@RequestMapping("/api/cart")
public class CartController {
    private final CartService cartService;

    public CartController(CartService cartService) {
        this.cartService = cartService;
    }

    @GetMapping
    public ResponseEntity<List<CartItemResponse>> getCartItems(HttpServletRequest request) {
        // 从拦截器注入的请求属性里拿当前登录用户ID，不用前端传
        JwtTokenProvider.JwtUser user = (JwtTokenProvider.JwtUser) request.getAttribute(JwtAuthenticationInterceptor.CURRENT_USER_ATTR);
        Long userId = user.userId();
        return ResponseEntity.ok(cartService.getCartItems(userId));
    }

    @PostMapping("/items")
    public ResponseEntity<CartItemResponse> addCartItem(@Valid @RequestBody AddCartItemRequest request, HttpServletRequest httpRequest) {
        JwtTokenProvider.JwtUser user = (JwtTokenProvider.JwtUser) httpRequest.getAttribute(JwtAuthenticationInterceptor.CURRENT_USER_ATTR);
        // 强制用Token里的用户ID，忽略请求体里传的userId，防止越权
        AddCartItemRequest secureRequest = new AddCartItemRequest(user.userId(), request.bookId(), request.number());
        return ResponseEntity.status(HttpStatus.CREATED).body(cartService.addCartItem(secureRequest));
    }

    @DeleteMapping("/items/{id}")
    public ResponseEntity<Void> removeCartItem(@PathVariable Long id, HttpServletRequest request) {
        JwtTokenProvider.JwtUser user = (JwtTokenProvider.JwtUser) request.getAttribute(JwtAuthenticationInterceptor.CURRENT_USER_ATTR);
        Long userId = user.userId();
        cartService.removeCartItem(userId, id);
        return ResponseEntity.noContent().build();
    }
}
