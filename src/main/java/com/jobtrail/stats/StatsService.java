package com.jobtrail.stats;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.jobtrail.application.JobApplication;
import com.jobtrail.application.JobApplicationRepository;
import com.jobtrail.application.StatusChange;
import com.jobtrail.application.StatusChangeRepository;

/**
 * Loads one user's applications and history (two queries), then hands them to StatsCalculator.
 * One person has at most a few hundred applications, so doing the math in Java is fast
 * and much easier to read and test than a big SQL query.
 */
@Service
public class StatsService {

    private final JobApplicationRepository applications;
    private final StatusChangeRepository statusChanges;
    private final Clock clock;

    public StatsService(JobApplicationRepository applications, StatusChangeRepository statusChanges, Clock clock) {
        this.applications = applications;
        this.statusChanges = statusChanges;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public StatsDto forUser(Long userId) {
        List<JobApplication> apps = applications.findByUserId(userId);
        List<Long> ids = apps.stream().map(JobApplication::getId).toList();
        Map<Long, List<StatusChange>> history = ids.isEmpty() ? Map.of()
                : statusChanges.findByApplicationIdInOrderByChangedAtAscIdAsc(ids).stream()
                        .collect(Collectors.groupingBy(StatusChange::getApplicationId));
        return StatsCalculator.compute(apps, history, LocalDate.now(clock), clock.getZone());
    }
}
