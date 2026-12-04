package com.jobtrail.config;

import java.time.Clock;
import java.time.ZoneId;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * One shared Clock so "today" can be faked in tests instead of calling LocalDate.now() everywhere.
 */
@Configuration
public class ClockConfig {

    /**
     * "Today" (for applied dates and follow-ups) is decided in this time zone,
     * so a job you apply to at 9 PM in Oklahoma isn't dated tomorrow (UTC).
     */
    @Bean
    public Clock clock(JobTrailProperties props) {
        String zone = props.timeZone() == null || props.timeZone().isBlank() ? "America/Chicago" : props.timeZone();
        return Clock.system(ZoneId.of(zone));
    }
}
