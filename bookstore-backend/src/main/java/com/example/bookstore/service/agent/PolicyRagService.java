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

@Service
public class PolicyRagService {

    private final Resource policyResource;
    private final TextEmbeddingService embeddingService;
    // 内存索引：存所有政策分块和对应的向量，项目启动时加载完
    private volatile List<PolicyChunk> index = List.of();

    public PolicyRagService(
            @Value("classpath:knowledge/store-policy.txt") Resource policyResource,
            TextEmbeddingService embeddingService
    ) {
        this.policyResource = policyResource;
        this.embeddingService = embeddingService;
    }

    // 项目启动后自动执行：加载政策文档，切分块，生成向量索引
    @PostConstruct
    public void initialize() {
        try {
            // 从资源目录读入政策文档全文
            String document = policyResource.getContentAsString(StandardCharsets.UTF_8);
            // 按章节切分成带向量的分块
            List<PolicyChunk> chunks = chunkDocument(document);
            if (chunks.isEmpty()) {
                throw new IllegalStateException("政策知识库没有生成任何文本分块");
            }
            // 不可变集合存索引，运行时只读不修改
            index = List.copyOf(chunks);
        } catch (IOException exception) {
            throw new UncheckedIOException("无法加载退换货与会员政策文档", exception);
        }
    }

    // RAG检索主方法：根据用户问题，返回最相关的政策分块
    public PolicySearchResult search(String query, int requestedTopK) {
        // 清理查询文本，空值兜底
        String safeQuery = query == null ? "" : query.trim();
        // topK限制在1-5之间，防止返回太多结果
        int topK = Math.max(1, Math.min(requestedTopK, 5));

        // 向量模型不可用时走降级模式，不假装正常检索
        if (!embeddingService.isAvailable()) {
            return new PolicySearchResult(
                    safeQuery,
                    "knowledge/store-policy.txt",
                    0,
                    List.of(),
                    true
            );
        }

        // 把用户问题向量化
        double[] queryEmbedding = embeddingService.embed(safeQuery);
        // 遍历所有分块算余弦相似度，按相似度从高到低排序，取前topK个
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

    // 返回知识库当前状态：是否就绪、向量模型是否可用、分块数量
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

    // 文档切分方法：按##二级标题把政策文档切成语义分块
    List<PolicyChunk> chunkDocument(String document) {
        List<PolicyChunk> chunks = new ArrayList<>();
        String currentSection = "政策概览";
        StringBuilder paragraph = new StringBuilder();
        int sequence = 1;

        for (String rawLine : document.split("\\R")) {
            String line = rawLine.trim();
            // 遇到二级标题：先把上一段内容存成块，更新当前章节名
            if (line.startsWith("## ")) {
                sequence = addChunk(chunks, sequence, currentSection, paragraph);
                currentSection = line.substring(3).trim();
                continue;
            }
            // 一级标题跳过，不进入分块内容
            if (line.startsWith("# ")) {
                continue;
            }
            // 遇到空行：一段内容结束，存成块
            if (line.isBlank()) {
                sequence = addChunk(chunks, sequence, currentSection, paragraph);
                continue;
            }
            // 普通行：拼接到当前段落里
            if (!paragraph.isEmpty()) {
                paragraph.append(' ');
            }
            paragraph.append(line);
        }
        // 文档最后一段收尾
        addChunk(chunks, sequence, currentSection, paragraph);
        return chunks;
    }

    // 单个分块处理：生成向量，加入索引，清空段落缓冲
    private int addChunk(
            List<PolicyChunk> chunks,
            int sequence,
            String section,
            StringBuilder paragraph
    ) {
        // 空段落不生成块
        if (paragraph.isEmpty()) {
            return sequence;
        }
        // 把章节名和内容拼起来，生成向量
        String content = section + "：" + paragraph;
        chunks.add(new PolicyChunk(
                "policy-chunk-" + sequence,
                section,
                content,
                embeddingService.embed(content)
        ));
        // 清空缓冲，准备存下一段
        paragraph.setLength(0);
        return sequence + 1;
    }

    // 计算查询和分块的余弦相似度，保留4位小数
    private double relevance(String query, double[] queryEmbedding, PolicyChunk chunk) {
        double score = embeddingService.cosineSimilarity(queryEmbedding, chunk.embedding());
        return Math.round(score * 10_000.0) / 10_000.0;
    }

    // 单个政策分块：ID、所属章节、原文内容、对应向量
    record PolicyChunk(
            String id,
            String section,
            String content,
            double[] embedding
    ) {
    }

    // 检索结果里的单条匹配项
    public record PolicyMatch(
            String chunkId,
            String section,
            String content,
            double score
    ) {
    }

    // RAG检索返回的完整结果
    public record PolicySearchResult(
            String query,
            String source,
            int matchCount,
            List<PolicyMatch> matches,
            boolean degraded
    ) {
    }
}
