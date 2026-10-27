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
    
    /** 系统提示词 */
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

    /**
     * 客服对话主入口
     */
    public AssistantChatResponse chat(String userMessage) {
        // 准备一个 traces 列表，专门记录 Agent 调用了哪些工具、传了什么参数、结果是什么，最后要返回给前端展示
        List<ToolCallTraceResponse> traces = new ArrayList<>();
        ArrayNode conversation = objectMapper.createArrayNode();
        
        // 把用户消息加到对话历史
        ObjectNode userInput = conversation.addObject();
        userInput.put("role", "user");
        userInput.put("content", userMessage);
        
        // 第一次请求大模型
        JsonNode response = responsesClient.createResponse(requestWithInput(conversation));

        // 循环：大模型要工具就执行，直到它不要了，最多执行 4 次
        for (int round = 0; round < MAX_TOOL_ROUNDS; round++) {
            // 看大模型这次返回是不是正常结束了
            ensureResponseCompleted(response);
            // 看看大模型这次回复里，有没有要求调用工具
            List<FunctionCall> calls = extractFunctionCalls(response);
            // 如果没有要求调工具，说明大模型已经想好怎么回答了，直接把最终文本和工具调用轨迹打包返回，对话结束
            if (calls.isEmpty()) {
                return new AssistantChatResponse(extractFinalText(response), List.copyOf(traces));
            }

            // 把大模型这次的输出加到对话历史里
            for (JsonNode outputItem : response.path("output")) {
                conversation.add(outputItem.deepCopy());
            }

            // 遍历大模型要调的工具，调用 executeTool 去真正执行。把执行结果（比如查到库存 5 本，或者超时了）记录下来放入 traces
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

                // 把工具的返回结果，包装成大模型能看懂的 function_call_output 格式，追加到对话历史里
                ObjectNode output = conversation.addObject();
                output.put("type", "function_call_output");
                output.put("call_id", call.callId());
                output.put("output", execution.result().toString());
            }

            // 带着更新后的对话历史（包含了用户提问、大模型调工具的要求、工具返回的真实数据），再次去问大模型
            response = responsesClient.createResponse(requestWithInput(conversation));
        }

        throw new DeepSeekApiException("模型连续请求工具次数过多，已停止本次对话");
    }

    // 负责把对话历史、系统提示词、工具定义打包成 HTTP 请求发给大模型。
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

    // 定义可用的工具列表，包括每个工具的名称、描述和参数要求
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

    // 创建一个工具定义对象，包括工具名称、描述和参数要求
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

    // 从大模型的响应中提取出所有的工具调用信息，返回一个 FunctionCall 列表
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
        // 尝试将工具调用参数解析为 JSON，如果失败则返回一个错误结果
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

        // 看大模型要调哪个工具。调 check_inventory 就去查库存，调 get_competitor_price 就去查竞品。如果调了一个没定义的工具，返回错误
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

    /**
     * 从DeepSeek接口返回的Json节点中，提取最终展示给用户的回答文本
     * 优先读取顶层 output_text；为空时，遍历output数组下type=message的节点，拼接output_text或refusal内容
     * @param response 接口返回的根JsonNode
     * @return 拼接完成的回答文本
     * @throws DeepSeekApiException 无法提取到有效回答文本时抛出异常
     */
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

    // 检查大模型这次请求是不是真的“完成”了。如果返回的状态不是 completed（比如触发了长度限制，或者遇到了内容审核），直接抛出异常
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
