package com.example.bookstore.service.assistant;

import com.example.bookstore.entity.Book;
import com.example.bookstore.repository.BookRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.regex.Pattern;

@Service
public class BookstoreSkillService {
    private static final Pattern ISBN_PATTERN = Pattern.compile("^[0-9]{5,13}$");
    private static final String TIMEOUT_DEMO_ISBN = "00000";

    private final BookRepository bookRepository;
    private final ObjectMapper objectMapper;
    private final long competitorTimeoutMs;

    public BookstoreSkillService(
            BookRepository bookRepository,
            ObjectMapper objectMapper,
            @Value("${assistant.competitor.timeout-ms:800}") long competitorTimeoutMs
    ) {
        this.bookRepository = bookRepository;
        this.objectMapper = objectMapper;
        this.competitorTimeoutMs = competitorTimeoutMs;
    }

    public ObjectNode check_inventory(String isbn) {
        String normalizedIsbn = normalizeIsbn(isbn);
        ObjectNode validationError = validateIsbn(normalizedIsbn);
        if (validationError != null) {
            return validationError;
        }

        Optional<Book> book = bookRepository.findFirstByIsbn(normalizedIsbn);
        if (book.isEmpty()) {
            return objectMapper.createObjectNode()
                    .put("success", true)
                    .put("found", false)
                    .put("isbn", normalizedIsbn)
                    .put("message", "本店没有找到该 ISBN 对应的图书");
        }

        Book value = book.get();
        int stock = value.getStock() == null ? 0 : value.getStock();
        return objectMapper.createObjectNode()
                .put("success", true)
                .put("found", true)
                .put("isbn", normalizedIsbn)
                .put("title", value.getTitle())
                .put("stock", stock)
                .put("available", stock > 0)
                .put("message", stock > 0 ? "当前有库存" : "当前无库存");
    }

    public ObjectNode get_competitor_price(String isbn) {
        String normalizedIsbn = normalizeIsbn(isbn);
        ObjectNode validationError = validateIsbn(normalizedIsbn);
        if (validationError != null) {
            return validationError;
        }

        CompletableFuture<ObjectNode> request = CompletableFuture.supplyAsync(
                () -> simulateCompetitorApi(normalizedIsbn)
        );

        try {
            return request.get(competitorTimeoutMs, TimeUnit.MILLISECONDS);
        } catch (TimeoutException exception) {
            request.cancel(true);
            return toolError(
                    "COMPETITOR_API_TIMEOUT",
                    "竞争对手价格接口响应超时，请稍后重试",
                    true
            );
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            return toolError(
                    "COMPETITOR_API_INTERRUPTED",
                    "竞争对手价格查询被中断，请稍后重试",
                    true
            );
        } catch (ExecutionException exception) {
            return toolError(
                    "COMPETITOR_API_ERROR",
                    "竞争对手价格接口暂时不可用",
                    true
            );
        }
    }

    private ObjectNode simulateCompetitorApi(String isbn) {
        try {
            long delay = TIMEOUT_DEMO_ISBN.equals(isbn)
                    ? competitorTimeoutMs + 250
                    : Math.min(120, Math.max(1, competitorTimeoutMs / 2));
            Thread.sleep(delay);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("模拟价格接口调用被中断", exception);
        }

        Optional<Book> book = bookRepository.findFirstByIsbn(isbn);
        if (book.isEmpty()) {
            return objectMapper.createObjectNode()
                    .put("success", true)
                    .put("found", false)
                    .put("isbn", isbn)
                    .put("competitor", "模拟友商书店")
                    .put("message", "竞争对手也没有找到该 ISBN 的价格信息");
        }

        Book value = book.get();
        int localPrice = value.getPrice() == null ? 0 : value.getPrice();
        int variationInCents = (Math.floorMod(isbn.hashCode(), 11) - 5) * 100;
        int competitorPrice = Math.max(100, localPrice + variationInCents);

        return objectMapper.createObjectNode()
                .put("success", true)
                .put("found", true)
                .put("isbn", isbn)
                .put("title", value.getTitle())
                .put("competitor", "模拟友商书店")
                .put("price", competitorPrice)
                .put("currency", "CNY")
                .put("priceUnit", "cent")
                .put("simulated", true);
    }

    private String normalizeIsbn(String isbn) {
        if (isbn == null) {
            return "";
        }
        return isbn.replace("-", "").replaceAll("\\s+", "").trim();
    }

    private ObjectNode validateIsbn(String isbn) {
        if (!ISBN_PATTERN.matcher(isbn).matches()) {
            return toolError(
                    "INVALID_ISBN",
                    "ISBN 必须由 5 到 13 位数字组成，请让用户检查后重新输入",
                    false
            );
        }
        return null;
    }

    private ObjectNode toolError(String code, String message, boolean retriable) {
        return objectMapper.createObjectNode()
                .put("success", false)
                .put("errorCode", code)
                .put("message", message)
                .put("retriable", retriable);
    }
}
