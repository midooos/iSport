package com.isport.dto;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

public record ChatResponse(String reply, ChatRequest.Context context, List<Recommendation> events,
                           Activity activity, String engine) {
    public record Counts(long total, long started, long upcoming, Map<String, Long> bySport) {}
    public record Activity(LocalDate firstDay, LocalDate lastDay, Counts registered, Counts organized) {}
}
