package com.jobtrail.stats;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import com.jobtrail.application.ApplicationStatus;
import com.jobtrail.application.JobApplication;
import com.jobtrail.application.Source;
import com.jobtrail.application.StatusChange;

import static com.jobtrail.application.ApplicationStatus.*;

/**
 * Unit test for the stats math on a small dataset where we can work out the answers by hand.
 */
class StatsCalculatorTest {

    private static final ZoneId ZONE = ZoneOffset.UTC;
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 3); // a Thursday

    private final List<JobApplication> apps = new ArrayList<>();
    private final Map<Long, List<StatusChange>> history = new HashMap<>();
    private long nextId = 1;

    /**
     * Adds an application that moved through the given statuses, one per day starting on appliedOn
     * (or today if it was never applied).
     */
    private JobApplication add(Source source, LocalDate appliedOn, ApplicationStatus... path) {
        JobApplication app = new JobApplication(1L);
        long id = nextId++;
        ReflectionTestUtils.setField(app, "id", id);
        app.setCompany("C" + id);
        app.setTitle("T");
        app.setSource(source);
        app.setAppliedOn(appliedOn);
        app.setStatus(path[path.length - 1]);

        List<StatusChange> changes = new ArrayList<>();
        LocalDate day = appliedOn != null ? appliedOn : TODAY;
        ApplicationStatus previous = null;
        for (ApplicationStatus s : path) {
            changes.add(new StatusChange(id, previous, s, day.atStartOfDay(ZONE).toInstant()));
            previous = s;
            day = day.plusDays(s == APPLIED ? 10 : 1); // response comes 10 days after applying
        }
        history.put(id, changes);
        apps.add(app);
        return app;
    }

    @Test
    void computesRatesFromHistoryNotJustCurrentStatus() {
        LocalDate d = TODAY.minusDays(20);
        add(Source.REFERRAL, d, APPLIED, INTERVIEWING, OFFER);   // responded + interviewed
        add(Source.REFERRAL, d, APPLIED, INTERVIEWING, REJECTED); // responded + interviewed (current status REJECTED!)
        add(Source.LINKEDIN, d, APPLIED, REJECTED);               // responded
        add(Source.LINKEDIN, d, APPLIED, GHOSTED);                // applied, no response
        add(Source.LINKEDIN, d, APPLIED);                         // applied, waiting
        add(Source.LINKEDIN, null, SAVED);                        // never applied
        add(Source.INDEED, null, SAVED, WITHDRAWN);               // never applied

        StatsDto stats = StatsCalculator.compute(apps, history, TODAY, ZONE);

        assertThat(stats.total()).isEqualTo(7);
        assertThat(stats.applied()).isEqualTo(5);
        assertThat(stats.responseRate()).isEqualTo(0.6);   // 3 of 5
        assertThat(stats.interviewRate()).isEqualTo(0.4);  // 2 of 5
        assertThat(stats.averageDaysToFirstResponse()).isEqualTo(10.0);
        assertThat(stats.byStatus().get(OFFER)).isEqualTo(1);
        assertThat(stats.byStatus().get(SAVED)).isEqualTo(1);
        assertThat(stats.byStatus().get(INTERVIEWING)).isZero();

        StatsDto.SourceStats referral = stats.bySource().stream()
                .filter(s -> s.source() == Source.REFERRAL).findFirst().orElseThrow();
        assertThat(referral.responseRate()).isEqualTo(1.0);
        StatsDto.SourceStats linkedin = stats.bySource().get(0); // most applications first
        assertThat(linkedin.source()).isEqualTo(Source.LINKEDIN);
        assertThat(linkedin.total()).isEqualTo(4);
        assertThat(linkedin.applied()).isEqualTo(3);
        assertThat(linkedin.responseRate()).isEqualTo(0.333);
    }

    @Test
    void emptyDataGivesZerosNotErrors() {
        StatsDto stats = StatsCalculator.compute(List.of(), Map.of(), TODAY, ZONE);
        assertThat(stats.total()).isZero();
        assertThat(stats.responseRate()).isZero();
        assertThat(stats.averageDaysToFirstResponse()).isNull();
        assertThat(stats.perWeek()).hasSize(8);
        assertThat(stats.bySource()).isEmpty();
    }

    @Test
    void countsApplicationsPerWeekForTheLastEightWeeks() {
        add(Source.OTHER, TODAY, APPLIED);                  // this week
        add(Source.OTHER, TODAY.minusDays(3), APPLIED);     // Monday this week
        add(Source.OTHER, TODAY.minusDays(4), APPLIED);     // Sunday -> last week
        add(Source.OTHER, TODAY.minusWeeks(7), APPLIED);    // oldest week shown
        add(Source.OTHER, TODAY.minusWeeks(9), APPLIED);    // too old, not shown

        StatsDto stats = StatsCalculator.compute(apps, history, TODAY, ZONE);

        assertThat(stats.perWeek()).hasSize(8);
        assertThat(stats.perWeek().get(7).weekStart()).isEqualTo(LocalDate.of(2026, 11, 30));
        assertThat(stats.perWeek().get(7).count()).isEqualTo(2);
        assertThat(stats.perWeek().get(6).count()).isEqualTo(1);
        assertThat(stats.perWeek().get(0).count()).isEqualTo(1);
        assertThat(stats.perWeek().stream().mapToLong(StatsDto.WeekCount::count).sum()).isEqualTo(4);
    }

    @Test
    void countsFollowUpsDueOnlyForWaitingApplications() {
        add(Source.OTHER, TODAY.minusDays(10), APPLIED).setFollowUpOn(TODAY.minusDays(3));
        add(Source.OTHER, TODAY.minusDays(1), APPLIED).setFollowUpOn(TODAY.plusDays(6));
        add(Source.OTHER, TODAY.minusDays(10), APPLIED, REJECTED).setFollowUpOn(TODAY.minusDays(3));

        assertThat(StatsCalculator.compute(apps, history, TODAY, ZONE).followUpsDue()).isEqualTo(1);
    }
}
