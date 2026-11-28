package com.example.bookstore.order.sse;

import com.example.bookstore.order.async.OrderJobStore;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import org.springframework.scheduling.annotation.Scheduled;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

@Component
@ConditionalOnProperty(name="coursework.enabled", havingValue="true")
public class OrderEvents {
    private final OrderJobStore store;
    private final ConcurrentHashMap<String,CopyOnWriteArrayList<SseEmitter>> clients=new ConcurrentHashMap<>();
    public OrderEvents(OrderJobStore store) { this.store=store; }
    // 按排队 ID 注册长连接，并在结束、超时或断开时清理订阅。
    public SseEmitter subscribe(String id) {
        var emitter=new SseEmitter(120_000L);
        var list=clients.computeIfAbsent(id,k->new CopyOnWriteArrayList<>()); list.add(emitter);
        Runnable cleanup=()->{list.remove(emitter); if(list.isEmpty()) clients.remove(id,list);};
        emitter.onCompletion(cleanup); emitter.onTimeout(()->{cleanup.run();complete(emitter);});
        emitter.onError(e->cleanup.run()); publish(id); return emitter;
    }
    // 读取任务当前状态。排队中发送 queued，处理结束发送 result 并关闭连接。
    public void publish(String id) {
        var list=clients.get(id); if(list==null) return;
        var result=store.get(id); boolean done=!"QUEUED".equals(result.get("status"));
        for(var emitter:list) synchronized(emitter) {
            if(!list.contains(emitter)) continue;
            try {
                emitter.send(SseEmitter.event().name(done?"result":"queued").id(id).data(result));
                if(done) {list.remove(emitter);complete(emitter);}
            } catch(Exception e) {list.remove(emitter);complete(emitter);}
        }
        if(list.isEmpty()) clients.remove(id,list);
    }
    private static void complete(SseEmitter emitter) {
        try {emitter.complete();} catch(IllegalStateException ignored) { /* Client already disconnected. */ }
    }
    // Polling also delivers results across multiple order-service instances and keeps the stream alive.
    @Scheduled(fixedDelay=2000)
    public void refresh() { for(var id:clients.keySet()) publish(id); }
}
