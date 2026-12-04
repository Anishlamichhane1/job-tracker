package com.jobtrail.application;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface StatusChangeRepository extends JpaRepository<StatusChange, Long> {

    List<StatusChange> findByApplicationIdOrderByChangedAtAscIdAsc(Long applicationId);

    List<StatusChange> findByApplicationIdInOrderByChangedAtAscIdAsc(Collection<Long> applicationIds);
}
