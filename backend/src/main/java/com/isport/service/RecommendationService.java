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
import com.isport.dto.ChatRequest.Context;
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
                ? "Ce sport figure dans tes inscriptions passées." : "Une des prochaines rencontres avec des places libres.";
            result.putIfAbsent(event.id(), new Recommendation(event, reason));
        }
        return List.copyOf(result.values());
    }

    List<Recommendation> search(Long userId, Context filters, LocalDateTime now) {
        var history = activity.pastSports(userId);
        var start = filters.period().start(now.toLocalDate());
        var end = filters.period().end(now.toLocalDate());
        return events.available(userId, now).stream()
            .filter(e -> !e.startsAt().toLocalDate().isBefore(start) && e.startsAt().toLocalDate().isBefore(end))
            .filter(e -> filters.fromTime() == null || !e.startsAt().toLocalTime().isBefore(filters.fromTime()))
            .filter(e -> filters.beforeTime() == null || e.startsAt().toLocalTime().isBefore(filters.beforeTime()))
            .filter(e -> filters.sport() == null || ChatFilters.sportMatches(e.sport(), filters.sport()))
            .filter(e -> filters.location() == null || ChatFilters.placeMatches(e.place(), filters.location()))
            .map(EventResponse::from)
            .sorted(Comparator.comparingLong((EventResponse e) ->
                history.getOrDefault(Event.toSportKey(e.sport()), 0L)).reversed())
            .limit(5)
            .map(e -> new Recommendation(e, reason(e, filters, history)))
            .toList();
    }

    private String reason(EventResponse event, Context filters, Map<String, Long> history) {
        if (history.containsKey(Event.toSportKey(event.sport()))) {
            return "Ce sport figure dans tes inscriptions passées.";
        }
        if (filters.sport() != null && filters.location() != null) return "Le sport et le lieu correspondent à ta recherche.";
        if (filters.fromTime() != null || filters.beforeTime() != null) return "Le début du match tombe dans ton créneau.";
        if (filters.sport() != null) return "Une place est libre pour le sport que tu as choisi.";
        if (filters.location() != null) return "Une rencontre ouverte dans le secteur demandé.";
        return "Parmi les prochaines rencontres avec des places libres.";
    }
}
