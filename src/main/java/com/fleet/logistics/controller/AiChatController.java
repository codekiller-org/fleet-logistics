package com.fleet.logistics.controller;

import com.fleet.logistics.service.GeminiAssistantService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Collections;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/ai")
@CrossOrigin(origins = "*")
public class AiChatController {

    private final GeminiAssistantService geminiService;

    public AiChatController(GeminiAssistantService geminiService) {
        this.geminiService = geminiService;
    }

    @PostMapping("/ask")
    @SuppressWarnings("unchecked")
    public ResponseEntity<Map<String, String>> ask(@RequestBody Map<String, Object> payload) {
        String question = String.valueOf(payload.getOrDefault("question", "")).trim();
        String role = String.valueOf(payload.getOrDefault("role", "CUSTOMER")).trim();

        Object rawHistory = payload.get("history");
        List<Map<String, String>> history = (rawHistory instanceof List)
                ? (List<Map<String, String>>) rawHistory
                : Collections.emptyList();

        if (question.isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("error", "Tafadhali andika swali."));
        }

        String answer = geminiService.ask(question, role, history);
        return ResponseEntity.ok(Map.of("answer", answer));
    }
}
