package com.example.bookstore.service.agent;

import com.example.bookstore.dto.response.AgentStepResponse;
import com.example.bookstore.dto.response.ShoppingAgentResponse;
import com.example.bookstore.exception.DeepSeekApiException;
import com.example.bookstore.service.assistant.DeepSeekResponsesClient;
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
import java.util.Comparator;
import java.util.List;

/**
 * 【作业3核心】智能导购Agent（ReAct模式实现）
 * 
 * ReAct = Reason + Act，思考和行动交替进行：
 * 循环流程：
 *   Thought（思考）→ Action（调用工具）→ Observation（看结果）→ 再思考 → ...
 * 直到大模型认为信息足够了，输出最终回答。
 * 
 * 两个工具：
 * 1. search_book_catalog：查书目（书名、作者、库存、价格）
 * 2. query_store_policy：查政策（退换货、会员规则）
 * 
 * 最多循环6轮，防止死循环。
 */
@Service
public class ShoppingAgentService {
    private static final Logger logger = LoggerFactory.getLogger(ShoppingAgentService.class);
    /** 最多ReAct循环轮数，防止死循环 */
    private static final int MAX_REACT_ITERATIONS = 6;
    
    /**
     * Agent系统提示词：告诉大模型它是谁、有什么工具、怎么用工具
     */
    private static final String AGENT_INSTRUCTIONS = """
            你是 E-Book-Store 的中文导购 Agent，采用 ReAct 模式完成任务。
            你有两个工具：search_book_catalog 用于检索真实书目，query_store_policy 用于从 RAG 知识库检索退换货和会员政策。
            用户要求推荐图书、查找主题、作者或分类时，必须调用 search_book_catalog，不得编造书目、库存或价格。
            用户询问退货、换货、退款、塑封、质量问题、会员、折扣或积分时，必须调用 query_store_policy，不得凭常识编造政策。
            同一个问题同时包含推荐与政策咨询时，先调用 search_book_catalog，再调用 query_store_policy；取得两个 Observation 后再生成最终回答。
            在每次调用工具之前，你必须先用中文输出一段简短的思考（Thought），说明你对用户问题的理解以及为什么需要调用该工具。思考控制在 1-3 句话，不要太长。输出思考后，再调用对应的工具。
            如果用户问题同时包含多个意图，你可以在一段思考后同时调用多个工具。
            回答推荐结果时说明书名、作者、推荐理由和价格；价格字段以人民币分为单位，应转换为元并保留两位小数。
            回答政策时只依据 RAG 检索片段，明确说明适用条件。若资料不足，应说明需要人工客服确认。
            最终回答应自然、准确，清晰区分图书推荐与政策结论。
            """;

    private final DeepSeekResponsesClient responsesClient;
    private final CatalogSearchService catalogSearchService;
    private final PolicyRagService policyRagService;
    private final ObjectMapper objectMapper;
    private final String model;

    public ShoppingAgentService(
            DeepSeekResponsesClient responsesClient,
            CatalogSearchService catalogSearchService,
            PolicyRagService policyRagService,
            ObjectMapper objectMapper,
            @Value("${deepseek.model:deepseek-flash}") String model
    ) {
        this.responsesClient = responsesClient;
        this.catalogSearchService = catalogSearchService;
        this.policyRagService = policyRagService;
        this.objectMapper = objectMapper;
        this.model = model;
    }

    public ShoppingAgentResponse chat(String userMessage) {
        List<AgentStepResponse> steps = new ArrayList<>();
        ArrayNode conversation = objectMapper.createArrayNode();
        ObjectNode userInput = conversation.addObject();
        userInput.put("role", "user");
        userInput.put("content", userMessage);
        AgentState state = AgentState.THOUGHT;
        JsonNode response = responsesClient.createResponse(requestWithInput(conversation));

        for (int round = 1; round <= MAX_REACT_ITERATIONS; round++) {
            ensureResponseCompleted(response);
            List<FunctionCall> calls = new ArrayList<>(extractFunctionCalls(response));
            if (calls.isEmpty()) {
                state = AgentState.FINISHED;
                return new ShoppingAgentResponse(
                        extractFinalText(response),
                        List.copyOf(steps),
                        state.name(),
                        steps.size()
                );
            }

            calls.sort(Comparator.comparingInt(call -> toolPriority(call.name())));
            String thought = extractThoughtFromResponse(response);
            for (JsonNode outputItem : response.path("output")) {
                conversation.add(outputItem.deepCopy());
            }

            for (FunctionCall call : calls) {
                // 多个工具调用时，每个用针对性的摘要，避免thought错位
                String resolvedThought;
                if (calls.size() > 1) {
                    resolvedThought = thoughtSummary(call.name());
                } else {
                    resolvedThought = thought.isBlank() ? thoughtSummary(call.name()) : thought;
                }
                logger.info("Agent ReAct: step={}, Thought={}", steps.size() + 1, resolvedThought);
                state = AgentState.ACTION;
                ToolExecution execution = executeTool(call);
                logger.info(
                        "Agent ReAct: step={}, Action={}, input={}",
                        steps.size() + 1,
                        call.name(),
                        execution.arguments()
                );
                state = AgentState.OBSERVATION;
                logger.info(
                        "Agent ReAct: step={}, Observation={}",
                        steps.size() + 1,
                        execution.result()
                );
                boolean success = execution.result().path("success").asBoolean(false);
                steps.add(new AgentStepResponse(
                        steps.size() + 1,
                        resolvedThought,
                        call.name(),
                        execution.arguments(),
                        execution.result(),
                        success ? "SUCCESS" : "ERROR"
                ));

                ObjectNode output = conversation.addObject();
                output.put("type", "function_call_output");
                output.put("call_id", call.callId());
                output.put("output", execution.result().toString());
            }

            state = AgentState.THOUGHT;
            response = responsesClient.createResponse(requestWithInput(conversation));
        }

        throw new DeepSeekApiException(
                "导购 Agent 超过最大 ReAct 循环次数，停止状态：" + state.name()
        );
    }

    private ObjectNode requestWithInput(ArrayNode conversation) {
        ObjectNode request = objectMapper.createObjectNode();
        request.put("model", model);
        request.put("instructions", AGENT_INSTRUCTIONS);
        request.put("tool_choice", "auto");
        request.put("max_output_tokens", 1200);
        request.set("tools", toolDefinitions());
        request.set("input", conversation.deepCopy());
        return request;
    }

    private ArrayNode toolDefinitions() {
        ArrayNode tools = objectMapper.createArrayNode();
        tools.add(searchCatalogTool());
        tools.add(queryPolicyTool());
        return tools;
    }

    private ObjectNode searchCatalogTool() {
        ObjectNode properties = objectMapper.createObjectNode();
        properties.set("query", stringProperty(
                "从用户需求提取的图书主题、书名、作者、ISBN 或分类关键词"
        ));
        properties.set("limit", integerProperty("最多返回的图书数量", 1, 5));
        return functionTool(
                "search_book_catalog",
                "检索 E-Book-Store 数据库中的真实书目、价格、库存和简介",
                properties,
                "query",
                "limit"
        );
    }

    private ObjectNode queryPolicyTool() {
        ObjectNode properties = objectMapper.createObjectNode();
        properties.set("query", stringProperty(
                "用户关于退换货、退款、塑封、质量问题、会员或积分的完整问题"
        ));
        properties.set("topK", integerProperty("需要返回的相关政策分块数量", 1, 5));
        return functionTool(
                "query_store_policy",
                "从已切分并 Embedding 化的书店政策知识库中执行向量相似度检索",
                properties,
                "query",
                "topK"
        );
    }

    private ObjectNode functionTool(
            String name,
            String description,
            ObjectNode properties,
            String... requiredFields
    ) {
        ObjectNode parameters = objectMapper.createObjectNode();
        parameters.put("type", "object");
        parameters.set("properties", properties);
        ArrayNode required = parameters.putArray("required");
        for (String field : requiredFields) {
            required.add(field);
        }
        parameters.put("additionalProperties", false);

        ObjectNode tool = objectMapper.createObjectNode();
        tool.put("type", "function");
        tool.put("name", name);
        tool.put("description", description);
        tool.put("strict", true);
        tool.set("parameters", parameters);
        return tool;
    }

    private ObjectNode stringProperty(String description) {
        ObjectNode property = objectMapper.createObjectNode();
        property.put("type", "string");
        property.put("description", description);
        property.put("minLength", 1);
        return property;
    }

    private ObjectNode integerProperty(String description, int minimum, int maximum) {
        ObjectNode property = objectMapper.createObjectNode();
        property.put("type", "integer");
        property.put("description", description);
        property.put("minimum", minimum);
        property.put("maximum", maximum);
        return property;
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
                throw new DeepSeekApiException("模型返回了不完整的 Agent Tool Call");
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
            return new ToolExecution(
                    objectMapper.createObjectNode(),
                    toolError("MALFORMED_TOOL_ARGUMENTS", "工具参数不是合法 JSON")
            );
        }

        try {
            ObjectNode result = objectMapper.createObjectNode();
            result.put("success", true);
            switch (call.name()) {
                case "search_book_catalog" -> result.set(
                        "data",
                        objectMapper.valueToTree(catalogSearchService.search(
                                arguments.path("query").asText(""),
                                arguments.path("limit").asInt(3)
                        ))
                );
                case "query_store_policy" -> result.set(
                        "data",
                        objectMapper.valueToTree(policyRagService.search(
                                arguments.path("query").asText(""),
                                arguments.path("topK").asInt(3)
                        ))
                );
                default -> {
                    return new ToolExecution(
                            arguments,
                            toolError("UNKNOWN_TOOL", "未知工具：" + call.name())
                    );
                }
            }
            return new ToolExecution(arguments, result);
        } catch (RuntimeException exception) {
            return new ToolExecution(
                    arguments,
                    toolError("TOOL_EXECUTION_FAILED", exception.getMessage())
            );
        }
    }

    private ObjectNode toolError(String code, String message) {
        return objectMapper.createObjectNode()
                .put("success", false)
                .put("errorCode", code)
                .put("message", message == null ? "工具执行失败" : message);
    }

    private String thoughtSummary(String toolName) {
        return switch (toolName) {
            case "search_book_catalog" -> "用户需要图书推荐或书目信息，先检索真实书目目录。";
            case "query_store_policy" -> "用户询问书店规则，需要从向量化政策知识库检索依据。";
            default -> "模型选择了一个工具，系统准备验证并执行。";
        };
    }

    private int toolPriority(String toolName) {
        return "search_book_catalog".equals(toolName) ? 0 : 1;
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
                if ("output_text".equals(content.path("type").asText())) {
                    if (!text.isEmpty()) {
                        text.append(System.lineSeparator());
                    }
                    text.append(content.path("text").asText());
                }
            }
        }
        if (text.isEmpty()) {
            throw new DeepSeekApiException("导购 Agent 没有返回可显示的最终回答");
        }
        return text.toString();
    }

    private String extractThoughtFromResponse(JsonNode response) {
        StringBuilder thought = new StringBuilder();
        for (JsonNode item : response.path("output")) {
            if (!"message".equals(item.path("type").asText())) {
                continue;
            }
            for (JsonNode content : item.path("content")) {
                if ("output_text".equals(content.path("type").asText())) {
                    if (!thought.isEmpty()) {
                        thought.append(" ");
                    }
                    thought.append(content.path("text").asText());
                }
            }
        }
        return thought.toString().trim();
    }

    private void ensureResponseCompleted(JsonNode response) {
        String status = response.path("status").asText("completed");
        if (!"completed".equals(status)) {
            throw new DeepSeekApiException("导购 Agent 响应未正常完成，状态：" + status);
        }
    }

    private enum AgentState {
        THOUGHT,
        ACTION,
        OBSERVATION,
        FINISHED
    }

    private record FunctionCall(String callId, String name, String arguments) {
    }

    private record ToolExecution(JsonNode arguments, ObjectNode result) {
    }
}
