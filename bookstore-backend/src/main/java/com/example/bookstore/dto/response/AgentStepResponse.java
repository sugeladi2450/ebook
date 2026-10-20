package com.example.bookstore.dto.response;

import com.fasterxml.jackson.databind.JsonNode;

public record AgentStepResponse(
        int iteration,
        String thought,
        String action,
        JsonNode actionInput,
        JsonNode observation,
        String status
) {
}
