package com.example.bookstore.inventory.client;

import org.apache.seata.core.context.RootContext;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import java.util.Map;

@Component
@ConditionalOnProperty(name="coursework.enabled", havingValue="true")
public class InventoryClient {
    private final RestClient client;
    private final String token;
    public InventoryClient(@Value("${coursework.inventory-url}") String url,
                           @Value("${coursework.internal-token}") String token) {
        this.client = RestClient.builder().baseUrl(url).build(); this.token = token;
    }
    public void setStock(Long bookId,int stock) {
        client.post().uri("/internal/inventory/stock").header("X-Internal-Token",token)
            .header(RootContext.KEY_XID,RootContext.getXID())
            .body(Map.of("bookId",bookId,"stock",stock)).retrieve().toBodilessEntity();
    }
    public int stock(Long bookId) {
        var row=client.get().uri("/internal/inventory/"+bookId).header("X-Internal-Token",token).retrieve().body(Map.class);
        return ((Number)row.get("stock")).intValue();
    }
    // 通过 HTTP 调用库存服务扣减库存，携带内部凭证和当前全局事务 XID。
    public void deduct(Long bookId, int quantity) {
        client.post().uri("/internal/inventory/deduct")
            .header("X-Internal-Token", token)
            .header(RootContext.KEY_XID, RootContext.getXID())
            .body(Map.of("bookId",bookId,"quantity",quantity)).retrieve().toBodilessEntity();
    }
}
