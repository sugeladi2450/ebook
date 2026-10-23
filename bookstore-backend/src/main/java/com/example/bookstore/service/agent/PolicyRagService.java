package com.example.bookstore.service.agent;

import com.example.bookstore.dto.response.KnowledgeStatusResponse;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * 【作业3核心】政策知识库RAG检索服务
 * 
 * RAG（Retrieval-Augmented Generation）原理：
 * 1. 初始化：把store-policy.txt政策文档按章节切成9个chunk
 * 2. 每个chunk都用BGE模型算出向量，存起来
 * 3. 用户提问：把问题也算出向量，和每个chunk的向量算余弦相似度
 * 4. 返回相似度最高的前2-3个chunk，作为大模型回答的参考依据
 * 
 * 这样大模型回答政策问题的时候，不是凭空编的，而是基于真实的政策文档内容。
 * 降级策略：向量模型加载失败时，返回degraded=true，不再假装正常检索。
 */
@Service
public class PolicyRagService {

    private final Resource policyResource;
    private final TextEmbeddingService embeddingService;
    /** 内存索引：所有政策分块及其向量 */
    private volatile List<PolicyChunk> index = List.of();

    public PolicyRagService(
            @Value("classpath:knowledge/store-policy.txt") Resource policyResource,
            TextEmbeddingService embeddingService
    ) {
        this.policyResource = policyResource;
        this.embeddingService = embeddingService;
    }

    @PostConstruct
    public void initialize() {
        try {
            String document = policyResource.getContentAsString(StandardCharsets.UTF_8);
            List<PolicyChunk> chunks = chunkDocument(document);
            if (chunks.isEmpty()) {
                throw new IllegalStateException("政策知识库没有生成任何文本分块");
            }
            index = List.copyOf(chunks);
        } catch (IOException exception) {
            throw new UncheckedIOException("无法加载退换货与会员政策文档", exception);
        }
    }

    public PolicySearchResult search(String query, int requestedTopK) {
        String safeQuery = query == null ? "" : query.trim();
        int topK = Math.max(1, Math.min(requestedTopK, 5));
        
        // 模型不可用时，返回降级结果
        if (!embeddingService.isAvailable()) {
            return new PolicySearchResult(
                    safeQuery,
                    "knowledge/store-policy.txt",
                    0,
                    List.of(),
                    true
            );
        }
        
        double[] queryEmbedding = embeddingService.embed(safeQuery);
        List<PolicyMatch> matches = index.stream()
                .map(chunk -> new PolicyMatch(
                        chunk.id(),
                        chunk.section(),
                        chunk.content(),
                        relevance(safeQuery, queryEmbedding, chunk)
                ))
                .sorted(Comparator.comparingDouble(PolicyMatch::score).reversed())
                .limit(topK)
                .toList();
        return new PolicySearchResult(
                safeQuery,
                "knowledge/store-policy.txt",
                matches.size(),
                matches,
                false
        );
    }

    public KnowledgeStatusResponse status() {
        boolean ready = !index.isEmpty();
        boolean embeddingAvailable = embeddingService.isAvailable();
        String status;
        if (!ready) {
            status = "NOT_READY";
        } else if (!embeddingAvailable) {
            status = "DEGRADED";
        } else {
            status = "READY";
        }
        return new KnowledgeStatusResponse(
                "knowledge/store-policy.txt",
                index.size(),
                TextEmbeddingService.DIMENSION,
                status,
                !embeddingAvailable
        );
    }

    List<PolicyChunk> chunkDocument(String document) {
        List<PolicyChunk> chunks = new ArrayList<>();
        String currentSection = "政策概览";
        StringBuilder paragraph = new StringBuilder();
        int sequence = 1;

        for (String rawLine : document.split("\\R")) {
            String line = rawLine.trim();
            if (line.startsWith("## ")) {
                sequence = addChunk(chunks, sequence, currentSection, paragraph);
                currentSection = line.substring(3).trim();
                continue;
            }
            if (line.startsWith("# ")) {
                continue;
            }
            if (line.isBlank()) {
                sequence = addChunk(chunks, sequence, currentSection, paragraph);
                continue;
            }
            if (!paragraph.isEmpty()) {
                paragraph.append(' ');
            }
            paragraph.append(line);
        }
        addChunk(chunks, sequence, currentSection, paragraph);
        return chunks;
    }

    private int addChunk(
            List<PolicyChunk> chunks,
            int sequence,
            String section,
            StringBuilder paragraph
    ) {
        if (paragraph.isEmpty()) {
            return sequence;
        }
        String content = section + "：" + paragraph;
        chunks.add(new PolicyChunk(
                "policy-chunk-" + sequence,
                section,
                content,
                embeddingService.embed(content)
        ));
        paragraph.setLength(0);
        return sequence + 1;
    }

    private double relevance(String query, double[] queryEmbedding, PolicyChunk chunk) {
        double score = embeddingService.cosineSimilarity(queryEmbedding, chunk.embedding());
        return Math.round(score * 10_000.0) / 10_000.0;
    }

    record PolicyChunk(
            String id,
            String section,
            String content,
            double[] embedding
    ) {
    }

    public record PolicyMatch(
            String chunkId,
            String section,
            String content,
            double score
    ) {
    }

    public record PolicySearchResult(
            String query,
            String source,
            int matchCount,
            List<PolicyMatch> matches,
            boolean degraded
    ) {
    }
}
