package com.jobtrail.application;

import java.util.EnumSet;
import java.util.Set;

/**
 * Pipeline: SAVED -> APPLIED -> INTERVIEWING -> OFFER,
 * or it ends early in REJECTED, GHOSTED or WITHDRAWN.
 */
public enum ApplicationStatus {
    SAVED, APPLIED, INTERVIEWING, OFFER, REJECTED, GHOSTED, WITHDRAWN;

    /** Statuses that mean the company answered (good or bad). */
    public static final Set<ApplicationStatus> RESPONSES = EnumSet.of(INTERVIEWING, OFFER, REJECTED);

    /** Statuses that mean you got at least an interview. */
    public static final Set<ApplicationStatus> INTERVIEWS = EnumSet.of(INTERVIEWING, OFFER);

    /** Statuses you can only reach after applying, so they also count as "applied". */
    public static final Set<ApplicationStatus> APPLIED_OR_LATER =
            EnumSet.of(APPLIED, INTERVIEWING, OFFER, REJECTED, GHOSTED);
}
