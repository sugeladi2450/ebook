package com.example.bookstore.dto.response;

import java.util.List;

public record ShoppingAgentResponse(
        String reply,
        List<AgentStepResponse> steps,
        String state,
        int iterations
) {
}
