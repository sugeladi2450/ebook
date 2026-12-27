package com.example.bookstore.service.agent;

import com.example.bookstore.entity.Book;
import com.example.bookstore.repository.BookRepository;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 书目检索工具（Function Calling）
 * 
 * 作用：给大模型提供"查书目"的能力，不让大模型自己编书。
 * 实现：SQL LIKE模糊查询，书名、作者、标签任一包含关键词就返回。
 * 
 * 大模型调用这个工具的时候，传一个关键词，它返回匹配的图书列表。
 * 这样大模型回答"有什么关于微服务的书"的时候，是基于真实数据库里的书，不是瞎编的。
 */
@Service
public class CatalogSearchService {
    // 数据库访问仓库：Spring 注入，负责真正去数据库里查书
    @org.springframework.beans.factory.annotation.Autowired(required=false)
    private com.example.bookstore.inventory.client.InventoryClient inventoryClient;
    private final BookRepository bookRepository;

    public CatalogSearchService(BookRepository bookRepository) {
        this.bookRepository = bookRepository;
    }

    /**
     * 查书工具入口：给大模型调用
     * @param query          用户问题里提取的关键词（书名 / 作者 / 分类）
     * @param requestedLimit 大模型要求的最大返回条数
     */
    public CatalogSearchResult search(String query, int requestedLimit) {
        // 空值兜底 + 去掉首尾空格，防止脏输入进数据库查询
        String safeQuery = query == null ? "" : query.trim();
        // 返回条数夹在 1~5 之间：防止模型传 0、负数或离谱的大数字
        int limit = Math.max(1, Math.min(requestedLimit, 5));
        // 关键词为空就直接返回空结果，不浪费一次数据库查询
        if (safeQuery.isBlank()) {
            return new CatalogSearchResult(safeQuery, 0, List.of());
        }
        // SQL LIKE 模糊查询：书名、作者、标签三个字段任一包含关键词即命中，
        // 按 id 升序返回，保证同一关键词每次查询结果顺序稳定
        List<Book> matched = bookRepository
                .findByTitleContainingOrAuthorContainingOrTagContainingOrderByIdAsc(
                        safeQuery, safeQuery, safeQuery);
        // 只取前 limit 本，转成给大模型看的精简结构（避免把整张实体表都塞给模型）
        var stocks = inventoryClient == null ? null : inventoryClient.stocks(
                matched.stream().limit(limit).map(Book::getId).toList());
        List<CatalogBook> matches = matched.stream()
                .limit(limit)
                .map(book -> toCatalogBook(book, 1.0, stocks == null ? book.getStock() : stocks.get(book.getId())))
                .toList();
        // 返回：查询词 + 命中条数 + 图书列表
        return new CatalogSearchResult(safeQuery, matches.size(), matches);
    }

    /**
     * 把数据库实体 Book 转成精简的 CatalogBook（只暴露大模型需要的字段）
     */
    private CatalogBook toCatalogBook(Book book, double relevanceScore, Integer quantity) {
        return new CatalogBook(
                book.getId(),          // 数据库主键，用于后续定位这本书
                book.getTitle(),       // 书名
                book.getAuthor(),      // 作者
                book.getIsbn(),        // ISBN 号
                book.getTag(),         // 分类标签
                book.getPrice(),       // 价格（单位：分，模型需要自行转换）
                quantity,       // 库存数量
                // 简介可能有多个字段来源，取第一个非空的，保证推荐理由有内容可写
                firstPresent(book.getListDesc(), book.getDescription(), book.getIntro()),
                relevanceScore         // 相关度分数（当前固定 1.0，仅占位）
        );
    }

    /**
     * 从多个字段里返回第一个非空的值，全空则返回空字符串
     */
    private String firstPresent(String... values) {
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                return value;
            }
        }
        return "";
    }

    // 精简书目结构：返回给大模型的单本书信息
    public record CatalogBook(
            Long id,
            String title,
            String author,
            String isbn,
            String category,
            Integer price,
            Integer stock,
            String summary,
            double relevanceScore
    ) {
    }

    // 检索结果结构：一次查书请求的完整返回
    public record CatalogSearchResult(
            String query,
            int matchCount,
            List<CatalogBook> books
    ) {
    }
}
