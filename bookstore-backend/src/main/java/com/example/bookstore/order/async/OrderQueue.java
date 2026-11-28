package com.example.bookstore.order.async;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.context.annotation.Bean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.slf4j.LoggerFactory;
import com.example.bookstore.order.transaction.OrderEventWorker;
import com.example.bookstore.order.sse.OrderEvents;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

@Service
@ConditionalOnProperty(name="coursework.enabled", havingValue="true")
public class OrderQueue {
    private final KafkaTemplate<String,String> kafka; private final OrderJobStore store;
    private final ObjectMapper mapper; private final OrderEventWorker worker; private final OrderEvents events;
    public OrderQueue(KafkaTemplate<String,String> kafka,OrderJobStore store,ObjectMapper mapper,OrderEventWorker worker,OrderEvents events) {
        this.kafka=kafka;this.store=store;this.mapper=mapper;this.worker=worker;this.events=events;
    }
    // 订单事件主题有 3 个分区、副本因子为 1，适用于演示用的单节点 Kafka。
    @Bean NewTopic orderTopic() { return new NewTopic("order-events",3,(short)1); }
    public Map<String,Object> submit(long userId,Object request,boolean direct,boolean simulateFailure) throws Exception {
        String id=UUID.randomUUID().toString();
        String json=mapper.writeValueAsString(Map.of("id",id,"request",request,"direct",direct,"simulateFailure",simulateFailure));
        store.create(id,userId,json);
        // 使用排队 ID 作为消息键。这里等待 Kafka 确认，订单业务由消费者另行执行。
        try { kafka.send("order-events",id,json).get(16,TimeUnit.SECONDS); }
        catch(Exception e) {
            store.failed(id,"Kafka publish failed");
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,"Kafka unavailable; order not accepted",e);
        }
        LoggerFactory.getLogger(getClass()).info("KAFKA_ACCEPTED queue={}",id);
        return Map.of("id",id,"queueId",id,"status","QUEUED","streamUrl","/api/orders/"+id+"/stream");
    }
    // 消费者收到消息后取出排队 ID，由 worker 执行实际下单和事务处理。
    @KafkaListener(topics="order-events",autoStartup="${coursework.enabled:false}")
    public void consume(String json) throws Exception {
        String id=mapper.readTree(json).path("id").asText();
        try { worker.process(id); }
        catch(Exception e) {
            // Global interceptor has already requested rollback before this durable failure notification.
            LoggerFactory.getLogger(getClass()).error("ORDER_FAILED queue={} cause={}",id,e.toString());
            store.failed(id,e.getMessage()==null?"Order failed":e.getMessage());
        }
        // 任务状态已保存，按排队 ID 通知 SSE 订阅方读取最终结果。
        events.publish(id);
    }
}
