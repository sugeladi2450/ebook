package com.example.bookstore.dto.response;

public record KnowledgeStatusResponse(
        String document,
        int chunkCount,
        int embeddingDimension,
        String status,
        boolean degraded
) {
}
