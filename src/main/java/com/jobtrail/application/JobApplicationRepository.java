package com.jobtrail.application;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

/**
 * Every method takes a userId. That's the rule that keeps users' data separate:
 * there is no "find by id" without the owner.
 */
public interface JobApplicationRepository
        extends JpaRepository<JobApplication, Long>, JpaSpecificationExecutor<JobApplication> {

    Optional<JobApplication> findByIdAndUserId(Long id, Long userId);

    Optional<JobApplication> findByUserIdAndUrl(Long userId, String url);

    List<JobApplication> findByUserId(Long userId);

    /** Follow-ups due today or earlier, only for jobs still waiting on an answer. */
    List<JobApplication> findByUserIdAndFollowUpOnLessThanEqualAndStatusInOrderByFollowUpOnAsc(
            Long userId, LocalDate date, List<ApplicationStatus> statuses);
}
