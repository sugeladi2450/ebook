package com.example.bookstore.controller;

import com.example.bookstore.dto.request.AssistantChatRequest;
import com.example.bookstore.dto.response.AssistantChatResponse;
import com.example.bookstore.service.assistant.AssistantService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/assistant")
public class AssistantController {
    private final AssistantService assistantService;

    public AssistantController(AssistantService assistantService) {
        this.assistantService = assistantService;
    }

    @PostMapping("/chat")
    public ResponseEntity<AssistantChatResponse> chat(
            @Valid @RequestBody AssistantChatRequest request
    ) {
        return ResponseEntity.ok(assistantService.chat(request.message()));
    }
}
