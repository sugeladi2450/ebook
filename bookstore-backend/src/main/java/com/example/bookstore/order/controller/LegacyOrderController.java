package com.example.bookstore.order.controller;
import com.example.bookstore.dto.request.*;
import com.example.bookstore.dto.response.OrderResponse;
import com.example.bookstore.service.OrderService;
import jakarta.validation.Valid;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.*;
@RestController
@RequestMapping("/api/orders")
@ConditionalOnProperty(name="coursework.enabled",havingValue="false",matchIfMissing=true)
public class LegacyOrderController {
 private final OrderService orderService;
 public LegacyOrderController(OrderService orderService) {this.orderService=orderService;}
    @PostMapping
    public ResponseEntity<OrderResponse> checkout(@Valid @RequestBody CheckoutRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(orderService.checkout(request));
    }

    @PostMapping("/direct")
    public ResponseEntity<OrderResponse> directCheckout(@Valid @RequestBody DirectCheckoutRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(orderService.directCheckout(request));
    }
}
