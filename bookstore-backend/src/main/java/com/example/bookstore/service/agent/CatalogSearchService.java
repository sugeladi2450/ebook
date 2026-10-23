package com.example.bookstore.service.agent;

import com.example.bookstore.entity.Book;
import com.example.bookstore.repository.BookRepository;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 【作业2/3共用】书目检索工具（Function Calling）
 * 
 * 作用：给大模型提供"查书目"的能力，不让大模型自己编书。
 * 实现：SQL LIKE模糊查询，书名、作者、标签任一包含关键词就返回。
 * 
 * 大模型调用这个工具的时候，传一个关键词，它返回匹配的图书列表。
 * 这样大模型回答"有什么关于微服务的书"的时候，是基于真实数据库里的书，不是瞎编的。
 */
@Service
public class CatalogSearchService {
    private final BookRepository bookRepository;

    public CatalogSearchService(BookRepository bookRepository) {
        this.bookRepository = bookRepository;
    }

    public CatalogSearchResult search(String query, int requestedLimit) {
        String safeQuery = query == null ? "" : query.trim();
        int limit = Math.max(1, Math.min(requestedLimit, 5));
        if (safeQuery.isBlank()) {
            return new CatalogSearchResult(safeQuery, 0, List.of());
        }
        // SQL LIKE 模糊查询：书名、作者、标签任一包含关键词即返回
        List<Book> matched = bookRepository
                .findByTitleContainingOrAuthorContainingOrTagContainingOrderByIdAsc(
                        safeQuery, safeQuery, safeQuery);
        List<CatalogBook> matches = matched.stream()
                .limit(limit)
                .map(book -> toCatalogBook(book, 1.0))
                .toList();
        return new CatalogSearchResult(safeQuery, matches.size(), matches);
    }

    private CatalogBook toCatalogBook(Book book, double relevanceScore) {
        return new CatalogBook(
                book.getId(),
                book.getTitle(),
                book.getAuthor(),
                book.getIsbn(),
                book.getTag(),
                book.getPrice(),
                book.getStock(),
                firstPresent(book.getListDesc(), book.getDescription(), book.getIntro()),
                relevanceScore
        );
    }

    private String firstPresent(String... values) {
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                return value;
            }
        }
        return "";
    }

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

    public record CatalogSearchResult(
            String query,
            int matchCount,
            List<CatalogBook> books
    ) {
    }
}
