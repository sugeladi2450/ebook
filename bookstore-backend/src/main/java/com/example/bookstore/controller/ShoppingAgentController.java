package com.example.bookstore.controller;

import com.example.bookstore.dto.request.AssistantChatRequest;
import com.example.bookstore.dto.response.KnowledgeStatusResponse;
import com.example.bookstore.dto.response.ShoppingAgentResponse;
import com.example.bookstore.service.agent.PolicyRagService;
import com.example.bookstore.service.agent.ShoppingAgentService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/shopping-agent")
public class ShoppingAgentController {
    private final ShoppingAgentService shoppingAgentService;
    private final PolicyRagService policyRagService;

    public ShoppingAgentController(
            ShoppingAgentService shoppingAgentService,
            PolicyRagService policyRagService
    ) {
        this.shoppingAgentService = shoppingAgentService;
        this.policyRagService = policyRagService;
    }

    @PostMapping("/chat")
    public ResponseEntity<ShoppingAgentResponse> chat(
            @Valid @RequestBody AssistantChatRequest request
    ) {
        return ResponseEntity.ok(shoppingAgentService.chat(request.message()));
    }

    @GetMapping("/knowledge/status")
    public ResponseEntity<KnowledgeStatusResponse> knowledgeStatus() {
        return ResponseEntity.ok(policyRagService.status());
    }
}
