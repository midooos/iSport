package com.isport.service;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import com.isport.dto.EventResponse;
import com.isport.dto.Recommendation;
import com.isport.entity.Event;
import com.isport.repository.ActivityRepository;

@Service
public class RecommendationService {
    private final ActivityRepository events;
    private final ActivityService activity;
    private final GrokClient grok;

    public RecommendationService(ActivityRepository events, ActivityService activity, GrokClient grok) {
        this.events = events;
        this.activity = activity;
        this.grok = grok;
    }

    public List<Recommendation> forUser(Long userId) {
        var history = activity.pastSports(userId);
        // Le tri stable conserve l'ordre chronologique de la requête dans chaque groupe.
        var candidates = events.available(userId, LocalDateTime.now()).stream()
            .map(EventResponse::from)
            .sorted(Comparator.comparing(e -> !history.containsKey(Event.toSportKey(e.sport()))))
            .limit(30).toList();
        // Pas de transaction ouverte pendant l'appel réseau.
        var rankings = grok.rank(history, candidates);
        Map<Long, EventResponse> current = (!grok.isConfigured() || candidates.isEmpty() ? candidates :
            events.available(userId, LocalDateTime.now()).stream().map(EventResponse::from).toList())
            .stream().collect(Collectors.toMap(EventResponse::id, Function.identity()));

        Map<Long, Recommendation> result = new LinkedHashMap<>();
        rankings.forEach((id, reason) -> {
            if (current.containsKey(id)) {
                result.put(id, new Recommendation(current.get(id), reason));
            }
        });
        for (var candidate : candidates) {
            if (result.size() >= 5) break;
            var event = current.get(candidate.id());
            if (event == null) continue;
            String reason = history.containsKey(Event.toSportKey(event.sport()))
                ? "Tu as déjà pratiqué ce sport." : "Une des prochaines rencontres avec des places libres.";
            result.putIfAbsent(event.id(), new Recommendation(event, reason));
        }
        return List.copyOf(result.values());
    }
}
