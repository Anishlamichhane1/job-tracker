package com.jobtrail.stats;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.jobtrail.application.ApplicationStatus;
import com.jobtrail.application.JobApplication;
import com.jobtrail.application.Source;
import com.jobtrail.application.StatusChange;
import com.jobtrail.stats.StatsDto.SourceStats;
import com.jobtrail.stats.StatsDto.WeekCount;

/**
 * Pure math: give it applications and their status history, get numbers back.
 * No database, no Spring, so it's easy to unit test with a hand-made dataset.
 *
 * Definitions:
 *  - "applied" = the application ever reached APPLIED or a stage that comes after applying
 *    (INTERVIEWING, OFFER, REJECTED, GHOSTED). A job saved then withdrawn never counts.
 *  - response rate = ever reached INTERVIEWING, OFFER or REJECTED / applied
 *  - interview rate = ever reached INTERVIEWING or OFFER / applied
 *  - days to first response = date of the first move from APPLIED to a response status
 *    minus applied_on, averaged over applications that have both.
 */
public final class StatsCalculator {

    static final int WEEKS = 8;

    private StatsCalculator() {
    }

    public static StatsDto compute(List<JobApplication> apps, Map<Long, List<StatusChange>> historyByApp,
            LocalDate today, ZoneId zone) {
        Map<ApplicationStatus, Long> byStatus = new EnumMap<>(ApplicationStatus.class);
        for (ApplicationStatus s : ApplicationStatus.values()) {
            byStatus.put(s, 0L);
        }
        Map<Source, long[]> sourceCounts = new EnumMap<>(Source.class); // [total, applied, responded]

        long applied = 0;
        long responded = 0;
        long interviewed = 0;
        long followUpsDue = 0;
        long responseDaysSum = 0;
        long responseDaysCount = 0;

        LocalDate thisWeek = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        LocalDate firstWeek = thisWeek.minusWeeks(WEEKS - 1);
        long[] weekCounts = new long[WEEKS];

        for (JobApplication app : apps) {
            byStatus.merge(app.getStatus(), 1L, Long::sum);
            List<StatusChange> history = historyByApp.getOrDefault(app.getId(), List.of());
            Set<ApplicationStatus> reached = reachedStatuses(app, history);

            boolean wasApplied = reached.stream().anyMatch(ApplicationStatus.APPLIED_OR_LATER::contains);
            boolean gotResponse = reached.stream().anyMatch(ApplicationStatus.RESPONSES::contains);
            boolean gotInterview = reached.stream().anyMatch(ApplicationStatus.INTERVIEWS::contains);

            long[] sc = sourceCounts.computeIfAbsent(app.getSource(), s -> new long[3]);
            sc[0]++;
            if (wasApplied) {
                applied++;
                sc[1]++;
                if (gotResponse) {
                    responded++;
                    sc[2]++;
                }
                if (gotInterview) {
                    interviewed++;
                }
            }

            Long days = daysToFirstResponse(app, history, zone);
            if (days != null) {
                responseDaysSum += days;
                responseDaysCount++;
            }

            if (app.getFollowUpOn() != null && !app.getFollowUpOn().isAfter(today)
                    && (app.getStatus() == ApplicationStatus.APPLIED
                            || app.getStatus() == ApplicationStatus.INTERVIEWING)) {
                followUpsDue++;
            }

            LocalDate appliedOn = app.getAppliedOn();
            if (appliedOn != null && !appliedOn.isBefore(firstWeek) && !appliedOn.isAfter(today)) {
                LocalDate weekStart = appliedOn.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
                int index = (int) ChronoUnit.WEEKS.between(firstWeek, weekStart);
                weekCounts[index]++;
            }
        }

        List<WeekCount> perWeek = new ArrayList<>();
        for (int i = 0; i < WEEKS; i++) {
            perWeek.add(new WeekCount(firstWeek.plusWeeks(i), weekCounts[i]));
        }

        List<SourceStats> bySource = new ArrayList<>();
        sourceCounts.forEach((source, c) -> bySource.add(new SourceStats(source, c[0], c[1], c[2], rate(c[2], c[1]))));
        bySource.sort(Comparator.comparingLong(SourceStats::total).reversed());

        Double avgDays = responseDaysCount == 0 ? null
                : Math.round(10.0 * responseDaysSum / responseDaysCount) / 10.0;

        return new StatsDto(apps.size(), byStatus, applied, rate(responded, applied), rate(interviewed, applied),
                avgDays, followUpsDue, perWeek, bySource);
    }

    /** Every status this application has ever had, from history plus its current status. */
    private static Set<ApplicationStatus> reachedStatuses(JobApplication app, List<StatusChange> history) {
        Set<ApplicationStatus> reached = EnumSet.of(app.getStatus());
        for (StatusChange change : history) {
            reached.add(change.getToStatus());
        }
        return reached;
    }

    private static Long daysToFirstResponse(JobApplication app, List<StatusChange> history, ZoneId zone) {
        if (app.getAppliedOn() == null) {
            return null;
        }
        return history.stream()
                .filter(c -> c.getFromStatus() == ApplicationStatus.APPLIED
                        && ApplicationStatus.RESPONSES.contains(c.getToStatus()))
                .min(Comparator.comparing(StatusChange::getChangedAt))
                .map(c -> LocalDate.ofInstant(c.getChangedAt(), zone))
                .map(responseDate -> Math.max(0, ChronoUnit.DAYS.between(app.getAppliedOn(), responseDate)))
                .orElse(null);
    }

    /** Rounded to 3 decimals; 0 when there's nothing to divide by. */
    private static double rate(long part, long whole) {
        return whole == 0 ? 0.0 : Math.round(1000.0 * part / whole) / 1000.0;
    }
}
