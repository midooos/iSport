package com.isport.dto;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ChatRequest(@NotBlank @Size(max = 400) String message, @Valid Context context,
                          @Size(max = 3) List<@NotBlank @Size(max = 400) String> previous) {
    public ChatRequest(String message, Context context) {
        this(message, context, null);
    }

    public enum Topic { EVENTS, ACTIVITY }

    // Bornes locales du calendrier des rencontres. La fin est toujours exclusive.
    public enum Period {
        TODAY, TOMORROW, WEEK, WEEKEND, MONTH, ANY;

        public LocalDate start(LocalDate today) {
            return switch (this) {
                case WEEK -> today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
                case WEEKEND -> WEEK.start(today).plusDays(5);
                case MONTH -> today.withDayOfMonth(1);
                case TOMORROW -> today.plusDays(1);
                default -> today;
            };
        }

        public LocalDate end(LocalDate today) {
            return switch (this) {
                case WEEK, WEEKEND -> WEEK.start(today).plusWeeks(1);
                case MONTH -> start(today).plusMonths(1);
                case ANY -> LocalDate.MAX;
                default -> start(today).plusDays(1);
            };
        }
    }

    // Aucun identifiant, résultat ou historique de messages n'est accepté comme source de données.
    public record Context(@NotNull Topic topic, @NotNull Period period,
                          @Size(max = 40) String sport, @Size(max = 80) String location,
                          LocalTime fromTime, LocalTime beforeTime) {
        public static Context events() {
            return new Context(Topic.EVENTS, Period.ANY, null, null, null, null);
        }

        public static Context activity(Period period) {
            return new Context(Topic.ACTIVITY, period == Period.ANY ? Period.WEEK : period, null, null, null, null);
        }
    }
}
