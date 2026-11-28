package com.example.bookstore.order.controller;

import com.example.bookstore.order.async.OrderQueue;
import com.example.bookstore.order.async.OrderJobStore;
import com.example.bookstore.order.sse.OrderEvents;
import com.example.bookstore.dto.request.CheckoutRequest;
import com.example.bookstore.dto.request.DirectCheckoutRequest;
import com.example.bookstore.config.JwtAuthenticationInterceptor;
import com.example.bookstore.service.auth.JwtTokenProvider.JwtUser;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import java.util.Map;

@RestController
// 订单接口的公共路径，下面的结算和 SSE 方法都挂在该路径下。
@RequestMapping("/api/orders")
@ConditionalOnProperty(name="coursework.enabled", havingValue="true")
public class QueuedOrderController {
    private final OrderQueue queue; private final OrderJobStore store; private final OrderEvents events;
    public QueuedOrderController(OrderQueue queue,OrderJobStore store,OrderEvents events) {
        this.queue=queue;this.store=store;this.events=events;
    }
    private void owner(long userId,HttpServletRequest servlet) {
        var user=(JwtUser)servlet.getAttribute(JwtAuthenticationInterceptor.CURRENT_USER_ATTR);
        if(user==null || user.userId()!=userId) throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Order belongs to another user");
    }
    // 购物车下单共用此入口。正常请求默认关闭故障注入，异常演示显式开启。
    @PostMapping
    public ResponseEntity<?> checkout(@Valid @RequestBody CheckoutRequest request,
            @RequestParam(defaultValue="false") boolean simulateFailure,HttpServletRequest servlet) throws Exception {
        owner(request.userId(),servlet); return ResponseEntity.accepted().body(queue.submit(request.userId(),request,false,simulateFailure));
    }
    @PostMapping("/direct")
    public ResponseEntity<?> direct(@Valid @RequestBody DirectCheckoutRequest request,
            @RequestParam(defaultValue="false") boolean simulateFailure,HttpServletRequest servlet) throws Exception {
        owner(request.userId(),servlet); return ResponseEntity.accepted().body(queue.submit(request.userId(),request,true,simulateFailure));
    }
    @GetMapping("/{id}/status")
    public Map<String,Object> status(@PathVariable String id,HttpServletRequest servlet) {
        var result=store.get(id); owner(((Number)result.get("userId")).longValue(),servlet); return result;
    }
    // 按排队 ID 建立 SSE 连接，校验任务归属后订阅订单状态。
    @GetMapping(value="/{id}/stream",produces=MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter stream(@PathVariable String id,HttpServletRequest servlet) {
        status(id,servlet); return events.subscribe(id);
    }
}
