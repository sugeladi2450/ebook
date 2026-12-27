package com.example.bookstore.service.agent;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

import static org.assertj.core.api.Assertions.assertThat;

class PolicyRagServiceTest {
    private PolicyRagService policyRagService;

    @BeforeEach
    void setUp() {
        TextEmbeddingService embeddingService = new TextEmbeddingService(System.getenv().getOrDefault("EMBEDDING_MODEL_DIR", "../.models/bge-small-zh-v1.5"));
        var path = System.getenv().getOrDefault("EMBEDDING_MODEL_DIR", "../.models/bge-small-zh-v1.5");
        org.junit.jupiter.api.Assumptions.assumeTrue(java.nio.file.Files.exists(java.nio.file.Path.of(path, "tokenizer.json")),
                "BGE integration test requires EMBEDDING_MODEL_DIR");
        embeddingService.init();
        policyRagService = new PolicyRagService(
                new ClassPathResource("knowledge/store-policy.txt"),
                embeddingService
        );
        policyRagService.initialize();
    }

    @Test
    void shouldLoadChunkEmbedAndRetrievePlasticSealPolicy() {
        PolicyRagService.PolicySearchResult result = policyRagService.search(
                "买了不喜欢，拆了塑封还能退吗",
                3
        );

        assertThat(policyRagService.status().status()).isEqualTo("READY");
        assertThat(policyRagService.status().chunkCount()).isGreaterThanOrEqualTo(8);
        assertThat(policyRagService.status().embeddingDimension())
                .isEqualTo(TextEmbeddingService.DIMENSION);
        assertThat(result.matches()).hasSize(3);
        assertThat(result.matches().get(0).section()).isEqualTo("塑封图书");
        assertThat(result.matches().get(0).content()).contains("不支持七天无理由退货");
        assertThat(result.source()).isEqualTo("knowledge/store-policy.txt");
    }
}
