package com.isport.controller;

import java.util.List;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.isport.dto.ActivityResponse;
import com.isport.dto.ChatRequest;
import com.isport.dto.ChatResponse;
import com.isport.service.AssistantChat;
import com.isport.dto.Recommendation;
import com.isport.service.ActivityService;
import com.isport.service.RecommendationService;

@RestController
@RequestMapping("/api/assistant")
public class AssistantController {
    private final ActivityService activity;
    private final RecommendationService recommendations;
    private final AssistantChat chat;

    public AssistantController(ActivityService activity, RecommendationService recommendations, AssistantChat chat) {
        this.activity = activity;
        this.recommendations = recommendations;
        this.chat = chat;
    }

    @PostMapping("/chat")
    public ChatResponse chat(@AuthenticationPrincipal Long userId, @Valid @RequestBody ChatRequest request) {
        return chat.reply(userId, request);
    }

    @GetMapping("/analytics")
    public ActivityResponse analytics(@AuthenticationPrincipal Long userId) {
        return activity.analytics(userId);
    }

    @GetMapping("/recommendations")
    public List<Recommendation> recommendations(@AuthenticationPrincipal Long userId) {
        return recommendations.forUser(userId);
    }
}
