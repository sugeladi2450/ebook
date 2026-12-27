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
        var factory = new org.springframework.http.client.SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(2000);
        factory.setReadTimeout(5000);
        this.client = RestClient.builder().requestFactory(factory).baseUrl(url).build();
        this.token = token;
    }
    public void remove(Long bookId) {
        client.delete().uri("/internal/inventory/"+bookId).header("X-Internal-Token",token)
            .header(RootContext.KEY_XID,RootContext.getXID()).retrieve().toBodilessEntity();
    }
    public void setStock(Long bookId,int stock) {
        client.post().uri("/internal/inventory/stock").header("X-Internal-Token",token)
            .header(RootContext.KEY_XID,RootContext.getXID())
            .body(Map.of("bookId",bookId,"stock",stock)).retrieve().toBodilessEntity();
    }
    public Map<Long,Integer> stocks(java.util.List<Long> ids) {
        var result = new java.util.HashMap<Long,Integer>();
        var unique = ids.stream().distinct().toList();
        for (int i=0; i<unique.size(); i+=100) {
            var batch = unique.subList(i, Math.min(i+100, unique.size()));
            var rows = client.post().uri("/internal/inventory/batch")
                    .header("X-Internal-Token", token).body(batch).retrieve()
                    .body(new org.springframework.core.ParameterizedTypeReference<Map<Long,Integer>>() {});
            if (rows == null || !rows.keySet().containsAll(batch))
                throw new IllegalStateException("Missing inventory rows");
            result.putAll(rows);
        }
        return result;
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
