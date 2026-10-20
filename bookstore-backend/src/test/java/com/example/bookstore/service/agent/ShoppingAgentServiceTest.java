package com.example.bookstore.service.agent;

import com.example.bookstore.dto.response.ShoppingAgentResponse;
import com.example.bookstore.service.assistant.DeepSeekResponsesClient;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class ShoppingAgentServiceTest {
    @Mock
    private DeepSeekResponsesClient responsesClient;

    @Mock
    private CatalogSearchService catalogSearchService;

    @Mock
    private PolicyRagService policyRagService;

    private ObjectMapper objectMapper;
    private ShoppingAgentService service;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper();
        service = new ShoppingAgentService(
                responsesClient,
                catalogSearchService,
                policyRagService,
                objectMapper,
                "deepseek-flash"
        );
    }

    @Test
    void shouldExecuteCatalogBeforePolicyAndReturnCompleteReactTrace() throws Exception {
        JsonNode toolCalls = objectMapper.readTree("""
                {
                  "status": "completed",
                  "output": [
                    {
                      "type": "message",
                      "content": [
                        {
                          "type": "output_text",
                          "text": "用户既想了解微软相关的书籍，又关心拆了塑封后能否退货。我需要分别查书目目录和政策知识库来回答这两个问题。"
                        }
                      ]
                    },
                    {
                      "type": "function_call",
                      "call_id": "call_policy",
                      "name": "query_store_policy",
                      "arguments": "{\\\"query\\\":\\\"拆了塑封还能退吗\\\",\\\"topK\\\":3}"
                    },
                    {
                      "type": "function_call",
                      "call_id": "call_catalog",
                      "name": "search_book_catalog",
                      "arguments": "{\\\"query\\\":\\\"微软\\\",\\\"limit\\\":3}"
                    }
                  ]
                }
                """);
        JsonNode finalAnswer = objectMapper.readTree("""
                {
                  "status": "completed",
                  "output": [
                    {
                      "type": "message",
                      "content": [
                        {
                          "type": "output_text",
                          "text": "推荐《刷新》。若非质量问题且塑封已拆，不支持七天无理由退货。"
                        }
                      ]
                    }
                  ]
                }
                """);
        CatalogSearchService.CatalogBook book = new CatalogSearchService.CatalogBook(
                1L, "刷新", "萨提亚·纳德拉", "9780000000001", "商业 / 科技",
                6900, 20, "微软转型", 8.5
        );
        CatalogSearchService.CatalogSearchResult catalogResult =
                new CatalogSearchService.CatalogSearchResult("微软", 1, List.of(book));
        PolicyRagService.PolicyMatch policyMatch = new PolicyRagService.PolicyMatch(
                "policy-chunk-2", "塑封图书", "塑封拆除后非质量问题不支持退货", 0.92
        );
        PolicyRagService.PolicySearchResult policyResult =
                new PolicyRagService.PolicySearchResult(
                        "拆了塑封还能退吗",
                        "knowledge/store-policy.txt",
                        1,
                        List.of(policyMatch)
                );

        given(responsesClient.createResponse(any(JsonNode.class)))
                .willReturn(toolCalls, finalAnswer);
        given(catalogSearchService.search("微软", 3)).willReturn(catalogResult);
        given(policyRagService.search("拆了塑封还能退吗", 3)).willReturn(policyResult);

        ShoppingAgentResponse result = service.chat(
                "我想要一本关于微软的书，另外如果买了不喜欢，拆了塑封还能退吗？"
        );

        assertThat(result.state()).isEqualTo("FINISHED");
        assertThat(result.reply()).contains("《刷新》").contains("塑封已拆");
        assertThat(result.steps()).hasSize(2);
        assertThat(result.steps()).extracting("action")
                .containsExactly("search_book_catalog", "query_store_policy");
        assertThat(result.steps()).extracting("status")
                .containsOnly("SUCCESS");
        assertThat(result.steps().get(0).thought()).contains("用户既想了解微软相关的书籍");
        assertThat(result.steps().get(1).thought()).contains("用户既想了解微软相关的书籍");
        assertThat(result.steps().get(1).observation().path("data")
                .path("source").asText()).isEqualTo("knowledge/store-policy.txt");

        ArgumentCaptor<JsonNode> requestCaptor = ArgumentCaptor.forClass(JsonNode.class);
        verify(responsesClient, times(2)).createResponse(requestCaptor.capture());
        JsonNode initialRequest = requestCaptor.getAllValues().get(0);
        assertThat(initialRequest.path("tools")).hasSize(2);
        assertThat(initialRequest.path("tools").get(0).path("name").asText())
                .isEqualTo("search_book_catalog");
        assertThat(initialRequest.path("tools").get(1).path("name").asText())
                .isEqualTo("query_store_policy");
        assertThat(initialRequest.path("tools").get(0).path("strict").asBoolean()).isTrue();

        JsonNode followUpRequest = requestCaptor.getAllValues().get(1);
        assertThat(followUpRequest.path("input")).hasSize(6);
        assertThat(followUpRequest.toString()).contains("function_call_output");
        assertThat(followUpRequest.toString()).contains("policy-chunk-2");
    }
}
