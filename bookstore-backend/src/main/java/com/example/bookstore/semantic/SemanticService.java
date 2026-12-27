package com.example.bookstore.semantic;

import com.example.bookstore.repository.BookRepository;
import com.example.bookstore.service.agent.TextEmbeddingService;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

@Service
public class SemanticService {
    private static final String COLLECTION = "book_vectors";
    private final RestClient client;
    private final TextEmbeddingService model;
    private final BookRepository books;
    private volatile boolean initialized;
    boolean enabled() { return initialized; }

    public SemanticService(@Value("${milvus.url:http://127.0.0.1:19530}") String url,
                           TextEmbeddingService model, BookRepository books) {
        this.client = RestClient.create(url + "/v2/vectordb");
        this.model = model;
        this.books = books;
    }

    private JsonNode post(String path, Map<String,?> params) {
        Map<String,Object> body = new HashMap<>(params);
        body.put("collectionName", COLLECTION);
        JsonNode response = client.post().uri("/" + path).body(body).retrieve().body(JsonNode.class);
        if (response == null || response.path("code").asInt(-1) != 0)
            throw new IllegalStateException("Milvus " + path + ": " + response);
        return response.path("data");
    }

    private double[] vector(String text) {
        double[] v = model.embed(text);
        // 原有 Agent 在模型离线时允许降级，向量检索不能写入零向量。
        if (v.length != 512 || !(Arrays.stream(v).map(x -> x*x).sum() > 0))
            throw new IllegalStateException("BGE unavailable");
        return v;
    }

    private Map<String,Object> field(String name, String type, Map<String,String> params) {
        return Map.of("fieldName", name, "dataType", type, "isPrimary", name.equals("book_id"),
                      "elementTypeParams", params);
    }

    @Bean
    @ConditionalOnProperty(name="semantic.seed", havingValue="true")
    ApplicationRunner indexCatalog() {
        return args -> {
            if (!post("collections/has", Map.of()).path("has").asBoolean()) {
                var fields = List.of(field("book_id","Int64",Map.of()),
                    field("title","VarChar",Map.of("max_length","1024")),
                    field("category","VarChar",Map.of("max_length","256")),
                    field("price","Int64",Map.of()),
                    field("intro","VarChar",Map.of("max_length","65535")),
                    field("embedding","FloatVector",Map.of("dim","512")));
                var index = Map.of("fieldName","embedding","indexName","semantic_hnsw",
                    "metricType","COSINE","indexType","HNSW","params",Map.of("M",16,"efConstruction",128));
                post("collections/create", Map.of("schema",Map.of("autoId",false,"fields",fields),
                     "indexParams",List.of(index)));
            }
            post("collections/load",Map.of());
            // Rebuild after collection loss and on first deployment. Changes after that
            // are delivered by the durable change queue, including deletes.
            int page = 0;
            org.springframework.data.domain.Page<com.example.bookstore.entity.Book> batch;
            do {
                batch = books.findAll(org.springframework.data.domain.PageRequest.of(
                        page++, 50, org.springframework.data.domain.Sort.by("id")));
                if (batch.isEmpty()) break;
                var ids = batch.stream().map(b -> b.getId()).toList();
                var indexed = new HashSet<Long>();
                post("entities/query",Map.of("filter","book_id in " + ids,
                        "consistencyLevel","Strong","outputFields",List.of("book_id")))
                        .forEach(row -> indexed.add(row.get("book_id").asLong()));
                upsert(batch.stream().filter(b -> !indexed.contains(b.getId())).toList());
            } while (batch.hasNext());
            initialized = true;
        };
    }

    void upsert(List<com.example.bookstore.entity.Book> batch) {
        var rows = batch.stream().map(b -> {
            String category = Objects.toString(b.getTag(), "图书").split("/", 2)[0].trim();
            String intro = Objects.toString(b.getIntro(), Objects.toString(b.getDescription(), ""));
            String text = String.join(" ", b.getTitle(), b.getAuthor(), b.getTag(), intro);
            return Map.of("book_id", b.getId(), "title", b.getTitle(), "category", category,
                    "price", Objects.requireNonNullElse(b.getPrice(), 0), "intro", intro,
                    "embedding", vector(text));
        }).toList();
        if (!rows.isEmpty()) post("entities/upsert", Map.of("data", rows));
    }

    void remove(List<Long> ids) {
        if (!ids.isEmpty()) post("entities/delete", Map.of("filter", "book_id in " + ids));
    }

    JsonNode search(String q, String category, Integer cents, int k) {
        if (!enabled()) throw new org.springframework.web.server.ResponseStatusException(
                org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE, "Semantic index is not ready");
        var filters = new ArrayList<String>();
        if (!category.isBlank()) filters.add("category == \"" + category + "\"");
        if (cents != null) filters.add("price <= " + cents);
        return post("entities/search",Map.of("data",List.of(vector(q)), "annsField","embedding",
            "limit",k,"filter",String.join(" and ",filters),"consistencyLevel","Strong",
            "outputFields",List.of("book_id","title","intro","category","price")));
    }
}
