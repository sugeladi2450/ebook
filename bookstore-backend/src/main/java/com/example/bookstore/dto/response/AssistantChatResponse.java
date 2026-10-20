package com.example.bookstore.dto.response;

import java.util.List;

public record AssistantChatResponse(
        String reply,
        List<ToolCallTraceResponse> toolCalls
) {
}
