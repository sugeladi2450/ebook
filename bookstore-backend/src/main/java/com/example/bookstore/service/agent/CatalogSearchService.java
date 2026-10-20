package com.example.bookstore.service.agent;

import com.example.bookstore.entity.Book;
import com.example.bookstore.repository.BookRepository;
import org.springframework.stereotype.Service;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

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

    private Set<String> features(String text) {
        Set<String> values = new LinkedHashSet<>();
        for (String word : text.split("\\s+")) {
            if (word.length() >= 2) {
                values.add(word);
            }
        }
        String compact = text.replace(" ", "");
        for (int index = 0; index + 1 < compact.length(); index++) {
            values.add(compact.substring(index, index + 2));
        }
        return values;
    }

    private int overlap(Set<String> left, Set<String> right) {
        int count = 0;
        for (String value : left) {
            if (right.contains(value)) {
                count++;
            }
        }
        return count;
    }

    private String normalize(String text) {
        if (text == null) {
            return "";
        }
        return Normalizer.normalize(text, Normalizer.Form.NFKC)
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^\\p{IsHan}a-z0-9]+", " ")
                .trim();
    }

    private List<String> nonNull(String... values) {
        List<String> result = new ArrayList<>();
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                result.add(value);
            }
        }
        return result;
    }

    private String firstPresent(String... values) {
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                return value;
            }
        }
        return "";
    }

    private record ScoredBook(Book book, double score) {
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
