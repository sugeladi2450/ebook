package com.example.bookstore.dto.response;

import com.fasterxml.jackson.databind.JsonNode;

public record ToolCallTraceResponse(
        String name,
        JsonNode arguments,
        JsonNode result,
        String status
) {
}
