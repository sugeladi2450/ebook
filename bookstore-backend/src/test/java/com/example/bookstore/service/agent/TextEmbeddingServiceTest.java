package com.example.bookstore.service.agent;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class TextEmbeddingServiceTest {
    private static TextEmbeddingService embeddingService;

    @BeforeAll
    static void loadModel() {
        embeddingService = new TextEmbeddingService(System.getenv().getOrDefault("EMBEDDING_MODEL_DIR", "../.models/bge-small-zh-v1.5"));
        var path = System.getenv().getOrDefault("EMBEDDING_MODEL_DIR", "../.models/bge-small-zh-v1.5");
        org.junit.jupiter.api.Assumptions.assumeTrue(java.nio.file.Files.exists(java.nio.file.Path.of(path, "tokenizer.json")),
                "BGE integration test requires EMBEDDING_MODEL_DIR");
        embeddingService.init();
    }

    @AfterAll
    static void closeModel() {
        embeddingService.close();
    }

    @Test
    void shouldCreateNormalizedEmbeddingAndRankRelatedTextHigher() {
        double[] query = embeddingService.embed("塑封拆开以后还能退货吗");
        double[] related = embeddingService.embed("塑封图书拆封后不支持无理由退货");
        double[] unrelated = embeddingService.embed("金卡会员购买纸质图书享受九折");

        assertThat(query).hasSize(TextEmbeddingService.DIMENSION);
        assertThat(embeddingService.cosineSimilarity(query, related))
                .isGreaterThan(embeddingService.cosineSimilarity(query, unrelated));
    }
}
