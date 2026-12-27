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
    /** 专门用来演示超时的ISBN */
    private static final String TIMEOUT_DEMO_ISBN = "00000";

    @org.springframework.beans.factory.annotation.Autowired(required=false)
    private com.example.bookstore.inventory.client.InventoryClient inventoryClient;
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

    /**
     * 查本店库存
     */
    public ObjectNode check_inventory(String isbn) {
        // 清理ISBN格式：去掉空格和横杠
        String normalizedIsbn = normalizeIsbn(isbn);
        
        // 校验ISBN格式（5-13位数字）
        ObjectNode validationError = validateIsbn(normalizedIsbn);
        if (validationError != null) {
            return validationError;
        }

        // 去数据库查这本书
        Optional<Book> book = bookRepository.findFirstByIsbn(normalizedIsbn);
        if (book.isEmpty()) {
            return objectMapper.createObjectNode()
                    .put("success", true)
                    .put("found", false)
                    .put("isbn", normalizedIsbn)
                    .put("message", "本店没有找到该 ISBN 对应的图书");
        }

        Book value = book.get();
        int stock = inventoryClient != null ? inventoryClient.stock(value.getId()) : value.getStock() == null ? 0 : value.getStock();
        return objectMapper.createObjectNode()
                .put("success", true)
                .put("found", true)
                .put("isbn", normalizedIsbn)
                .put("title", value.getTitle())
                .put("stock", stock)
                .put("available", stock > 0)
                .put("message", stock > 0 ? "当前有库存" : "当前无库存");
    }

    /**
     * 查竞争对手价格，异步调用带超时控制
     */
    public ObjectNode get_competitor_price(String isbn) {
        String normalizedIsbn = normalizeIsbn(isbn);
        ObjectNode validationError = validateIsbn(normalizedIsbn);
        if (validationError != null) {
            return validationError;
        }

        // 异步调用竞品API，不阻塞当前线程
        CompletableFuture<ObjectNode> request = CompletableFuture.supplyAsync(
                () -> simulateCompetitorApi(normalizedIsbn)
        );

        try {
            // 等待结果，超时时间800ms
            return request.get(competitorTimeoutMs, TimeUnit.MILLISECONDS);
        } catch (TimeoutException exception) {
            // 超时了，取消请求，返回一个带有 COMPETITOR_API_TIMEOUT 的错误，并标记为 “可重试（true）”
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

    /**
     * 模拟竞争对手API，带网络延迟
     */
    private ObjectNode simulateCompetitorApi(String isbn) {
        try {
            // 如果传入的特制测试 ISBN 是 "00000"，就强行休眠超过超时时间（必超时）；如果是正常 ISBN，就随机休眠几十毫秒
            long delay = TIMEOUT_DEMO_ISBN.equals(isbn)
                    ? competitorTimeoutMs + 250
                    : Math.min(120, Math.max(1, competitorTimeoutMs / 2));
            Thread.sleep(delay);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("模拟价格接口调用被中断", exception);
        }

        Optional<Book> book = bookRepository.findFirstByIsbn(isbn);
        // 如果本店也没有：返回"竞争对手也没找到该 ISBN"
        if (book.isEmpty()) {
            return objectMapper.createObjectNode()
                    .put("success", true)
                    .put("found", false)
                    .put("isbn", isbn)
                    .put("competitor", "模拟友商书店")
                    .put("message", "竞争对手也没有找到该 ISBN 的价格信息");
        }

        // 如果查到了：用本地价格作为基准，利用 ISBN 字符串的哈希值算出一个 -5 到 +5 元左右的随机波动值（variationInCents），模拟竞品的定价
        Book value = book.get();
        int localPrice = value.getPrice() == null ? 0 : value.getPrice();
        int variationInCents = (Math.floorMod(isbn.hashCode(), 11) - 5) * 100;
        int competitorPrice = Math.max(100, localPrice + variationInCents);

        // 返回包含竞品名称、价格（单位：分）、币种等信息的 JSON，并打上 simulated: true 的假数据标记。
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
        // 把字符串里所有的横杠 - 和所有的空白字符全删掉
        return isbn.replace("-", "").replaceAll("\\s+", "").trim();
    }

    private ObjectNode validateIsbn(String isbn) {
        // 拿正则表达式 ^[0-9]{5,13}$ 去套，看是不是 5 到 13 位的纯数字
        if (!ISBN_PATTERN.matcher(isbn).matches()) {
            return toolError(
                    "INVALID_ISBN",
                    "ISBN 必须由 5 到 13 位数字组成，请让用户检查后重新输入",
                    false
            );
        }
        return null;
    }

    // 专门用来生成标准格式的 JSON 错误对象。包含：是否成功（false）、错误码、错误信息，以及 retriable（是否可重试）
    private ObjectNode toolError(String code, String message, boolean retriable) {
        return objectMapper.createObjectNode()
                .put("success", false)
                .put("errorCode", code)
                .put("message", message)
                .put("retriable", retriable);
    }
}
