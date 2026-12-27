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
            // 仅初始化演示书目，主键与书城详情页一致。价格全程使用分。
            var rows = books.findAll(org.springframework.data.domain.PageRequest.of(0, 50,
                org.springframework.data.domain.Sort.by("id"))).stream().map(b -> {
                String category = Objects.toString(b.getTag(),"其他").split("/",2)[0].trim();
                String intro = Objects.toString(b.getIntro(),Objects.toString(b.getDescription(),""));
                return Map.of("book_id",b.getId(),"title",b.getTitle(),"category",category,
                    "price",b.getPrice(),"intro",intro,"embedding",
                    vector(String.join(" ",b.getTitle(),b.getAuthor(),b.getTag(),intro)));
            }).toList();
            if (!rows.isEmpty()) {
                post("entities/upsert",Map.of("data",rows));
                // Upsert 已确认后，落盘和建索引交给 Milvus，避免同步 Flush 阻塞启动。
                // 强一致读取核对本批主键，不能用旧数据的总行数代替。
                var ids = rows.stream().map(row -> row.get("book_id")).toList();
                var stored = post("entities/query", Map.of("filter", "book_id in " + ids,
                    "outputFields", List.of("book_id"), "consistencyLevel", "Strong"));
                if (stored.size() != ids.size())
                    throw new IllegalStateException("Incomplete Milvus catalog");
            }
        };
    }

    JsonNode search(String q, String category, Integer cents, int k) {
        var filters = new ArrayList<String>();
        if (!category.isBlank()) filters.add("category == \"" + category + "\"");
        if (cents != null) filters.add("price <= " + cents);
        return post("entities/search",Map.of("data",List.of(vector(q)), "annsField","embedding",
            "limit",k,"filter",String.join(" and ",filters),"consistencyLevel","Strong",
            "outputFields",List.of("book_id","title","intro","category","price")));
    }
}
