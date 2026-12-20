package com.isport.service;

import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.isport.dto.ActivityResponse;
import com.isport.dto.ChatResponse.Activity;
import com.isport.dto.ChatResponse.Counts;
import com.isport.dto.ChatRequest.Period;
import com.isport.repository.ActivityRepository;

@Service
@Transactional(readOnly = true)
public class ActivityService {
    private final ActivityRepository activity;

    public ActivityService(ActivityRepository activity) {
        this.activity = activity;
    }

    public Activity overview(Long userId, Period period, LocalDateTime now) {
        var start = period.start(now.toLocalDate()).atStartOfDay();
        var end = period.end(now.toLocalDate()).atStartOfDay();
        return new Activity(start.toLocalDate(), end.toLocalDate().minusDays(1),
            counts(activity.registrations(userId, start, end, now)),
            counts(activity.organized(userId, start, end, now)));
    }

    private Counts counts(java.util.List<ActivityRepository.SportCount> rows) {
        Map<String, Long> sports = new LinkedHashMap<>();
        long total = 0;
        long started = 0;
        for (var row : rows) {
            total += row.getTotal();
            started += row.getCompleted();
            sports.put(row.getSport(), row.getTotal());
        }
        return new Counts(total, started, total - started, sports);
    }

    public ActivityResponse analytics(Long userId) {
        Map<String, Long> months = new LinkedHashMap<>();
        for (var row : activity.byMonth(userId)) {
            months.put(YearMonth.of(row.getYearNumber(), row.getMonthNumber()).toString(), row.getTotal());
        }
        Map<String, Long> sports = new LinkedHashMap<>();
        long joined = 0;
        long completed = 0;
        for (var row : activity.bySport(userId, LocalDateTime.now())) {
            sports.put(row.getSport(), row.getTotal());
            joined += row.getTotal();
            completed += row.getCompleted();
        }
        return new ActivityResponse(joined, completed, activity.countByOrganizer_Id(userId), sports, months);
    }

    public Map<String, Long> pastSports(Long userId) {
        Map<String, Long> sports = new LinkedHashMap<>();
        for (var row : activity.bySport(userId, LocalDateTime.now())) {
            if (row.getCompleted() > 0) {
                sports.put(row.getSport(), row.getCompleted());
            }
        }
        return sports;
    }
}
