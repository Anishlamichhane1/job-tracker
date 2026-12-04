package com.jobtrail.stats;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import com.jobtrail.application.ApplicationStatus;
import com.jobtrail.application.Source;

/**
 * Everything the dashboard's stats cards and charts need, in one response.
 * Rates are fractions from 0.0 to 1.0 (the frontend turns 0.25 into "25%").
 * averageDaysToFirstResponse is null when there's no data yet.
 */
public record StatsDto(
        long total,
        Map<ApplicationStatus, Long> byStatus,
        long applied,
        double responseRate,
        double interviewRate,
        Double averageDaysToFirstResponse,
        long followUpsDue,
        List<WeekCount> perWeek,
        List<SourceStats> bySource) {

    public record WeekCount(LocalDate weekStart, long count) {
    }

    public record SourceStats(Source source, long total, long applied, long responded, double responseRate) {
    }
}
