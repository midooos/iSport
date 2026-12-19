package com.isport.service;

import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.isport.dto.ActivityResponse;
import com.isport.repository.ActivityRepository;

@Service
@Transactional(readOnly = true)
public class ActivityService {
    private final ActivityRepository activity;

    public ActivityService(ActivityRepository activity) {
        this.activity = activity;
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
