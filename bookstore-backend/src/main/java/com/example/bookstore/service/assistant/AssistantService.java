package com.example.bookstore.service.assistant;

import com.example.bookstore.dto.response.AssistantChatResponse;
import com.example.bookstore.dto.response.ToolCallTraceResponse;
import com.example.bookstore.exception.DeepSeekApiException;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

@Service
public class AssistantService {
    private static final Logger logger = LoggerFactory.getLogger(AssistantService.class);
    private static final int MAX_TOOL_ROUNDS = 4;
    private static final String ASSISTANT_INSTRUCTIONS = """
            你是 E-Book-Store 的中文客服助手。
            用户询问本店库存时必须调用 check_inventory，不得猜测库存。
            用户询问竞争对手价格时必须调用 get_competitor_price，不得编造价格。
            如果用户同时询问库存和竞品价格，应调用两个工具。
            ISBN 应整理为不含空格和连字符的数字字符串再传给工具。
            如果工具返回 INVALID_ISBN，请指出格式问题并请用户提供正确 ISBN，不要自行编造。
            如果工具返回超时或可重试错误，请如实说明，并建议稍后重试。
            金额工具结果以人民币分为单位，回答用户时请转换为人民币元并保留两位小数。
            最终回答应简洁、自然，并明确区分本店库存与模拟竞争对手价格。
            """;

    private final DeepSeekResponsesClient responsesClient;
    private final BookstoreSkillService skillService;
    private final ObjectMapper objectMapper;
    private final String model;

    public AssistantService(
            DeepSeekResponsesClient responsesClient,
            BookstoreSkillService skillService,
            ObjectMapper objectMapper,
            @Value("${deepseek.model:deepseek-flash}") String model
    ) {
        this.responsesClient = responsesClient;
        this.skillService = skillService;
        this.objectMapper = objectMapper;
        this.model = model;
    }

    public AssistantChatResponse chat(String userMessage) {
        List<ToolCallTraceResponse> traces = new ArrayList<>();
        ArrayNode conversation = objectMapper.createArrayNode();
        ObjectNode userInput = conversation.addObject();
        userInput.put("role", "user");
        userInput.put("content", userMessage);
        JsonNode response = responsesClient.createResponse(requestWithInput(conversation));

        for (int round = 0; round < MAX_TOOL_ROUNDS; round++) {
            ensureResponseCompleted(response);
            List<FunctionCall> calls = extractFunctionCalls(response);
            if (calls.isEmpty()) {
                return new AssistantChatResponse(extractFinalText(response), List.copyOf(traces));
            }

            for (JsonNode outputItem : response.path("output")) {
                conversation.add(outputItem.deepCopy());
            }

            for (FunctionCall call : calls) {
                ToolExecution execution = executeTool(call);
                traces.add(new ToolCallTraceResponse(
                        call.name(),
                        execution.arguments(),
                        execution.result(),
                        execution.result().path("success").asBoolean(false) ? "success" : "error"
                ));

                logger.info(
                        "Assistant tool call: name={}, arguments={}, result={}",
                        call.name(),
                        execution.arguments(),
                        execution.result()
                );

                ObjectNode output = conversation.addObject();
                output.put("type", "function_call_output");
                output.put("call_id", call.callId());
                output.put("output", execution.result().toString());
            }

            response = responsesClient.createResponse(requestWithInput(conversation));
        }

        throw new DeepSeekApiException("模型连续请求工具次数过多，已停止本次对话");
    }

    private ObjectNode requestWithInput(ArrayNode conversation) {
        ObjectNode request = baseRequest();
        request.set("input", conversation.deepCopy());
        return request;
    }

    private ObjectNode baseRequest() {
        ObjectNode request = objectMapper.createObjectNode();
        request.put("model", model);
        request.put("instructions", ASSISTANT_INSTRUCTIONS);
        request.put("tool_choice", "auto");
        request.put("max_output_tokens", 800);
        request.set("tools", toolDefinitions());
        return request;
    }

    private ArrayNode toolDefinitions() {
        ArrayNode tools = objectMapper.createArrayNode();
        tools.add(functionTool(
                "check_inventory",
                "根据 ISBN 查询 E-Book-Store 数据库中的实时库存。用户询问是否有货、还剩多少本时使用。"
        ));
        tools.add(functionTool(
                "get_competitor_price",
                "根据 ISBN 调用模拟的外部竞争对手接口查询价格。用户询问别家、友商或竞争对手价格时使用。"
        ));
        return tools;
    }

    private ObjectNode functionTool(String name, String description) {
        ObjectNode isbn = objectMapper.createObjectNode();
        isbn.put("type", "string");
        isbn.put("description", "去除空格和连字符后的 ISBN，必须是 5 到 13 位数字");
        isbn.put("pattern", "^[0-9]{5,13}$");

        ObjectNode properties = objectMapper.createObjectNode();
        properties.set("isbn", isbn);

        ObjectNode parameters = objectMapper.createObjectNode();
        parameters.put("type", "object");
        parameters.set("properties", properties);
        parameters.set("required", objectMapper.createArrayNode().add("isbn"));
        parameters.put("additionalProperties", false);

        ObjectNode tool = objectMapper.createObjectNode();
        tool.put("type", "function");
        tool.put("name", name);
        tool.put("description", description);
        tool.put("strict", true);
        tool.set("parameters", parameters);
        return tool;
    }

    private List<FunctionCall> extractFunctionCalls(JsonNode response) {
        List<FunctionCall> calls = new ArrayList<>();
        for (JsonNode item : response.path("output")) {
            if (!"function_call".equals(item.path("type").asText())) {
                continue;
            }
            String callId = item.path("call_id").asText();
            String name = item.path("name").asText();
            String arguments = item.path("arguments").asText("{}");
            if (callId.isBlank() || name.isBlank()) {
                throw new DeepSeekApiException("模型返回了不完整的 Tool Call");
            }
            calls.add(new FunctionCall(callId, name, arguments));
        }
        return calls;
    }

    private ToolExecution executeTool(FunctionCall call) {
        JsonNode arguments;
        try {
            arguments = objectMapper.readTree(call.arguments());
        } catch (JsonProcessingException exception) {
            ObjectNode malformed = toolError(
                    "MALFORMED_TOOL_ARGUMENTS",
                    "模型生成的工具参数不是合法 JSON，请使用正确的 ISBN 参数重试",
                    true
            );
            return new ToolExecution(objectMapper.createObjectNode(), malformed);
        }

        String isbn = arguments.path("isbn").asText("");
        JsonNode result = switch (call.name()) {
            case "check_inventory" -> skillService.check_inventory(isbn);
            case "get_competitor_price" -> skillService.get_competitor_price(isbn);
            default -> toolError(
                    "UNKNOWN_TOOL",
                    "未知工具：" + call.name(),
                    false
            );
        };
        return new ToolExecution(arguments, result);
    }

    private ObjectNode toolError(String code, String message, boolean retriable) {
        return objectMapper.createObjectNode()
                .put("success", false)
                .put("errorCode", code)
                .put("message", message)
                .put("retriable", retriable);
    }

    private String extractFinalText(JsonNode response) {
        String directText = response.path("output_text").asText();
        if (!directText.isBlank()) {
            return directText;
        }

        StringBuilder text = new StringBuilder();
        for (JsonNode item : response.path("output")) {
            if (!"message".equals(item.path("type").asText())) {
                continue;
            }
            for (JsonNode content : item.path("content")) {
                String type = content.path("type").asText();
                if ("output_text".equals(type)) {
                    appendText(text, content.path("text").asText());
                } else if ("refusal".equals(type)) {
                    appendText(text, content.path("refusal").asText());
                }
            }
        }

        if (text.isEmpty()) {
            throw new DeepSeekApiException("模型没有返回可显示的最终回答");
        }
        return text.toString();
    }

    private void appendText(StringBuilder target, String value) {
        if (value == null || value.isBlank()) {
            return;
        }
        if (!target.isEmpty()) {
            target.append(System.lineSeparator());
        }
        target.append(value);
    }

    private void ensureResponseCompleted(JsonNode response) {
        String status = response.path("status").asText("completed");
        if (!"completed".equals(status)) {
            throw new DeepSeekApiException("模型响应未正常完成，状态：" + status);
        }
    }

    private record FunctionCall(String callId, String name, String arguments) {
    }

    private record ToolExecution(JsonNode arguments, JsonNode result) {
    }
}
