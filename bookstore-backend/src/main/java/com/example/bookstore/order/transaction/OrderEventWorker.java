package com.example.bookstore.order.transaction;

import com.example.bookstore.order.async.OrderJobStore;
import com.example.bookstore.dto.request.CheckoutRequest;
import com.example.bookstore.dto.request.DirectCheckoutRequest;
import com.example.bookstore.service.OrderService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.seata.spring.annotation.GlobalTransactional;
import org.apache.seata.core.context.RootContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@ConditionalOnProperty(name="coursework.enabled", havingValue="true")
public class OrderEventWorker {
    private static final Logger log=LoggerFactory.getLogger(OrderEventWorker.class);
    private final OrderJobStore store; private final OrderService orders; private final ObjectMapper mapper;
    private final boolean failureDemo; private final long delay;
    public OrderEventWorker(OrderJobStore store, OrderService orders, ObjectMapper mapper,
            @Value("${coursework.failure-demo-enabled:false}") boolean failureDemo,
            @Value("${coursework.processing-delay-ms:0}") long delay) {
        this.store=store;this.orders=orders;this.mapper=mapper;this.failureDemo=failureDemo;this.delay=delay;
    }
    // 在 Kafka 消费线程内开启全局事务，覆盖库存 RPC、订单写入和异常注入。
    @GlobalTransactional(name="kafka-order", rollbackFor=Exception.class)
    @Transactional
    public void process(String id) throws Exception {
        // 锁住排队任务并检查状态，避免已处理的任务再次扣减库存。
        var rows=store.selectLockedJob(id);
        if(rows.isEmpty()) throw new IllegalArgumentException("Unknown queue ID");
        var row=rows.getFirst(); if(!"QUEUED".equals(row.get("status"))) return;
        var payload=mapper.readTree(row.get("payload").toString());
        // 在后台模拟处理耗时，让客户端先拿到排队 ID。
        if(delay>0) Thread.sleep(delay);
        var order=payload.path("direct").asBoolean()
                ? orders.directCheckout(mapper.treeToValue(payload.get("request"),DirectCheckoutRequest.class))
                : orders.checkout(mapper.treeToValue(payload.get("request"),CheckoutRequest.class));
        log.info("ORDER_SAVED queue={} order={} xid={}",id,order.id(),RootContext.getXID());
        // 下单调用返回后注入故障，让全局事务撤销已执行的库存扣减。
        if(failureDemo && payload.path("simulateFailure").asBoolean()) {
            log.warn("SIMULATED RuntimeException after inventory RPC and order INSERT xid={}",RootContext.getXID());
            throw new RuntimeException("Simulated order failure after stock deduction");
        }
        store.markSucceeded(id,mapper.writeValueAsString(order));
    }
}
