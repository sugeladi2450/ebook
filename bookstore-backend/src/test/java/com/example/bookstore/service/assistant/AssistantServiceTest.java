package com.example.bookstore.service.assistant;

import com.example.bookstore.dto.response.AssistantChatResponse;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
@DisplayName("智能助手 Function Calling 编排")
class AssistantServiceTest {
    private static final String ISBN = "9787208194601";

    @Mock
    private DeepSeekResponsesClient responsesClient;

    @Mock
    private BookstoreSkillService skillService;

    private ObjectMapper objectMapper;
    private AssistantService assistantService;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper();
        assistantService = new AssistantService(
                responsesClient,
                skillService,
                objectMapper,
                "deepseek-flash"
        );
    }

    @Test
    @DisplayName("解析两个 Tool Call、执行函数、回传结果并获取最终回答")
    void shouldCompleteToolCallingLoop() throws Exception {
        JsonNode toolCallResponse = objectMapper.readTree("""
                {
                  "id": "resp_tool_calls",
                  "status": "completed",
                  "output": [
                    {
                      "type": "function_call",
                      "call_id": "call_inventory",
                      "name": "check_inventory",
                      "arguments": "{\\\"isbn\\\":\\\"9787208194601\\\"}"
                    },
                    {
                      "type": "function_call",
                      "call_id": "call_price",
                      "name": "get_competitor_price",
                      "arguments": "{\\\"isbn\\\":\\\"9787208194601\\\"}"
                    }
                  ]
                }
                """);
        JsonNode finalResponse = objectMapper.readTree("""
                {
                  "id": "resp_final",
                  "status": "completed",
                  "output": [
                    {
                      "type": "message",
                      "content": [
                        {
                          "type": "output_text",
                          "text": "本店还有 18 本，模拟友商售价为 58.00 元。"
                        }
                      ]
                    }
                  ]
                }
                """);

        ObjectNode inventoryResult = objectMapper.createObjectNode()
                .put("success", true)
                .put("found", true)
                .put("stock", 18);
        ObjectNode priceResult = objectMapper.createObjectNode()
                .put("success", true)
                .put("found", true)
                .put("price", 5800)
                .put("priceUnit", "cent");

        given(responsesClient.createResponse(any(JsonNode.class)))
                .willReturn(toolCallResponse, finalResponse);
        given(skillService.check_inventory(ISBN)).willReturn(inventoryResult);
        given(skillService.get_competitor_price(ISBN)).willReturn(priceResult);

        AssistantChatResponse result = assistantService.chat(
                "帮我查一下这本书还有多少本，顺便看看别家卖多少钱"
        );

        assertThat(result.reply()).contains("18 本").contains("58.00 元");
        assertThat(result.toolCalls()).hasSize(2);
        assertThat(result.toolCalls()).extracting("name")
                .containsExactly("check_inventory", "get_competitor_price");

        ArgumentCaptor<JsonNode> requestCaptor = ArgumentCaptor.forClass(JsonNode.class);
        verify(responsesClient, times(2)).createResponse(requestCaptor.capture());

        JsonNode initialRequest = requestCaptor.getAllValues().get(0);
        assertThat(initialRequest.path("tools")).hasSize(2);
        assertThat(initialRequest.path("tools").get(0).path("strict").asBoolean()).isTrue();
        assertThat(initialRequest.path("tools").get(0).path("parameters")
                .path("required").get(0).asText()).isEqualTo("isbn");
        assertThat(initialRequest.path("input")).hasSize(1);
        assertThat(initialRequest.path("input").get(0).path("role").asText())
                .isEqualTo("user");

        JsonNode followUpRequest = requestCaptor.getAllValues().get(1);
        assertThat(followUpRequest.has("previous_response_id")).isFalse();
        assertThat(followUpRequest.has("store")).isFalse();
        assertThat(followUpRequest.path("input")).hasSize(5);
        assertThat(followUpRequest.path("input").get(1).path("type").asText())
                .isEqualTo("function_call");
        assertThat(followUpRequest.path("input").get(1).path("call_id").asText())
                .isEqualTo("call_inventory");
        assertThat(followUpRequest.path("input").get(3).path("type").asText())
                .isEqualTo("function_call_output");
        assertThat(followUpRequest.path("input").get(3).path("call_id").asText())
                .isEqualTo("call_inventory");
    }
}
