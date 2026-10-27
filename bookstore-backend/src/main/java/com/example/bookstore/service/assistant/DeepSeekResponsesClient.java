package com.example.bookstore.service.assistant;

import com.example.bookstore.exception.AssistantConfigurationException;
import com.example.bookstore.exception.DeepSeekApiException;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.time.Duration;

/**
 * DeepSeek Responses API 客户端：序列化请求 → 调 /responses 接口 → 解析响应，
 * 底层异常统一转成业务异常，调用方无需感知 JDK HTTP 细节。
 */
@Component
public class DeepSeekResponsesClient {
    private final ObjectMapper objectMapper;  // Jackson：请求/响应 JSON 处理
    private volatile HttpClient httpClient;   // 懒加载，volatile 保证多线程安全发布
    private final String apiKey;              // API 密钥，未配置时为空串
    private final URI responsesUri;           // /responses 完整请求地址
    private final Duration requestTimeout;    // 单次请求总超时

    public DeepSeekResponsesClient(
            ObjectMapper objectMapper,
            @Value("${deepseek.api-key:}") String apiKey,
            @Value("${deepseek.base-url:https://api.deepseek.com}") String baseUrl,
            @Value("${deepseek.timeout-seconds:30}") long timeoutSeconds
    ) {
        this.objectMapper = objectMapper;
        // 空值兜底 + 去空白，统一用 isBlank() 判断是否配置
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        // 去掉 baseUrl 末尾斜杠，避免拼出 "//responses"
        this.responsesUri = URI.create(baseUrl.replaceAll("/+$", "") + "/responses");
        this.requestTimeout = Duration.ofSeconds(timeoutSeconds);
    }

    /**
     * 发送一次请求并返回响应 JSON。
     */
    public JsonNode createResponse(JsonNode payload) {
        // 快速失败：配置缺失提前暴露，避免发无效请求
        if (apiKey.isBlank()) {
            throw new AssistantConfigurationException(
                    "智能助手尚未配置 DEEPSEEK_API_KEY，请设置环境变量后重启后端"
            );
        }

        // 把上层传进来的 Java 对象（Payload）转换成 JSON 字符串。如果转换失败，抛出业务异常
        final String requestBody;
        try {
            requestBody = objectMapper.writeValueAsString(payload);
        } catch (JsonProcessingException exception) {
            throw new DeepSeekApiException("无法序列化模型请求", exception);
        }

        // 调用 JDK 自带的 HttpRequest 组装 POST 请求，带上 Authorization: Bearer <apiKey> 头，带上 Content-Type: application/json，并设置整体超时时间
        HttpRequest request = HttpRequest.newBuilder(responsesUri)
                .timeout(requestTimeout)
                .header("Authorization", "Bearer " + apiKey)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(requestBody))
                .build();

        try {
            HttpResponse<String> response = httpClient().send(
                    request,
                    HttpResponse.BodyHandlers.ofString()
            );
            // 如果状态码不是 2xx（比如 401 没权限、429 限流、500 服务器挂了），调用 apiErrorMessage 提取错误信息，抛出业务异常
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new DeepSeekApiException(apiErrorMessage(response.statusCode(), response.body()));
            }
            return objectMapper.readTree(response.body()); // 如果状态码是 2xx，把返回的 JSON 字符串解析成 JsonNode 树，交给上层处理
        } catch (HttpTimeoutException exception) {
            throw new DeepSeekApiException("DeepSeek API 请求超时，请稍后重试", exception);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt(); // 恢复中断标志，让上层感知任务被取消
            throw new DeepSeekApiException("DeepSeek API 请求被中断", exception);
        } catch (IOException exception) {
            throw new DeepSeekApiException("无法连接 DeepSeek API，请检查网络和 API 配置", exception);
        } catch (UncheckedIOException exception) {
            throw new DeepSeekApiException("无法初始化 DeepSeek API 网络客户端", exception);
        }
    }

    // 懒加载 HttpClient：双重检查锁，避免每次请求都加锁
    private HttpClient httpClient() {
        HttpClient current = httpClient; // 第一重检查：无锁快速路径
        if (current != null) {
            return current;
        }
        synchronized (this) { // 第二重检查：防止并发重复创建
            if (httpClient == null) {
                // 连接超时单独收紧到 10 秒内，让网络故障快速暴露；总超时仍由 requestTimeout 兜底
                httpClient = HttpClient.newBuilder()
                        .connectTimeout(Duration.ofSeconds(Math.min(requestTimeout.toSeconds(), 10)))
                        .build();
            }
            return httpClient;
        }
    }

    // 从错误响应 {"error":{"message":...}} 提取信息；非 JSON 时回退通用提示
    private String apiErrorMessage(int statusCode, String responseBody) {
        try {
            JsonNode body = objectMapper.readTree(responseBody);
            String message = body.path("error").path("message").asText();
            if (!message.isBlank()) {
                return "DeepSeek API 返回 " + statusCode + "：" + message;
            }
        } catch (JsonProcessingException ignored) {
            // 响应体不是合法 JSON（如网关错误页），忽略
        }
        return "DeepSeek API 返回异常状态码 " + statusCode;
    }
}
