package com.isport.controller;

import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.isport.dto.ActivityResponse;
import com.isport.dto.Recommendation;
import com.isport.service.ActivityService;
import com.isport.service.RecommendationService;

@RestController
@RequestMapping("/api/assistant")
public class AssistantController {
    private final ActivityService activity;
    private final RecommendationService recommendations;

    public AssistantController(ActivityService activity, RecommendationService recommendations) {
        this.activity = activity;
        this.recommendations = recommendations;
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
