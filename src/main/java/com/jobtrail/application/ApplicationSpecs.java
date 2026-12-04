package com.jobtrail.application;

import java.util.Locale;

import org.springframework.data.jpa.domain.Specification;

/**
 * Small, reusable WHERE-clause pieces for the list endpoint.
 * They're combined with .and(...) only when the filter is actually given.
 */
final class ApplicationSpecs {

    private ApplicationSpecs() {
    }

    static Specification<JobApplication> ownedBy(Long userId) {
        return (root, query, cb) -> cb.equal(root.get("userId"), userId);
    }

    static Specification<JobApplication> hasStatus(ApplicationStatus status) {
        return (root, query, cb) -> cb.equal(root.get("status"), status);
    }

    /** Case-insensitive search in company, title, location and notes. */
    static Specification<JobApplication> matches(String text) {
        String pattern = "%" + text.toLowerCase(Locale.ROOT)
                .replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
        return (root, query, cb) -> cb.or(
                cb.like(cb.lower(root.get("company")), pattern, '\\'),
                cb.like(cb.lower(root.get("title")), pattern, '\\'),
                cb.like(cb.lower(root.get("location")), pattern, '\\'),
                cb.like(cb.lower(root.get("notes")), pattern, '\\'));
    }
}
