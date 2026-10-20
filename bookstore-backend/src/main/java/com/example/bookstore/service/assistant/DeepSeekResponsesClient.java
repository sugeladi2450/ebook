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

@Component
public class DeepSeekResponsesClient {
    private final ObjectMapper objectMapper;
    private volatile HttpClient httpClient;
    private final String apiKey;
    private final URI responsesUri;
    private final Duration requestTimeout;

    public DeepSeekResponsesClient(
            ObjectMapper objectMapper,
            @Value("${deepseek.api-key:}") String apiKey,
            @Value("${deepseek.base-url:https://api.deepseek.com}") String baseUrl,
            @Value("${deepseek.timeout-seconds:30}") long timeoutSeconds
    ) {
        this.objectMapper = objectMapper;
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.responsesUri = URI.create(baseUrl.replaceAll("/+$", "") + "/responses");
        this.requestTimeout = Duration.ofSeconds(timeoutSeconds);
    }

    public JsonNode createResponse(JsonNode payload) {
        if (apiKey.isBlank()) {
            throw new AssistantConfigurationException(
                    "智能助手尚未配置 DEEPSEEK_API_KEY，请设置环境变量后重启后端"
            );
        }

        final String requestBody;
        try {
            requestBody = objectMapper.writeValueAsString(payload);
        } catch (JsonProcessingException exception) {
            throw new DeepSeekApiException("无法序列化模型请求", exception);
        }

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
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new DeepSeekApiException(apiErrorMessage(response.statusCode(), response.body()));
            }
            return objectMapper.readTree(response.body());
        } catch (HttpTimeoutException exception) {
            throw new DeepSeekApiException("DeepSeek API 请求超时，请稍后重试", exception);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new DeepSeekApiException("DeepSeek API 请求被中断", exception);
        } catch (IOException exception) {
            throw new DeepSeekApiException("无法连接 DeepSeek API，请检查网络和 API 配置", exception);
        } catch (UncheckedIOException exception) {
            throw new DeepSeekApiException("无法初始化 DeepSeek API 网络客户端", exception);
        }
    }

    private HttpClient httpClient() {
        HttpClient current = httpClient;
        if (current != null) {
            return current;
        }
        synchronized (this) {
            if (httpClient == null) {
                httpClient = HttpClient.newBuilder()
                        .connectTimeout(Duration.ofSeconds(Math.min(requestTimeout.toSeconds(), 10)))
                        .build();
            }
            return httpClient;
        }
    }

    private String apiErrorMessage(int statusCode, String responseBody) {
        try {
            JsonNode body = objectMapper.readTree(responseBody);
            String message = body.path("error").path("message").asText();
            if (!message.isBlank()) {
                return "DeepSeek API 返回 " + statusCode + "：" + message;
            }
        } catch (JsonProcessingException ignored) {
        }
        return "DeepSeek API 返回异常状态码 " + statusCode;
    }
}
