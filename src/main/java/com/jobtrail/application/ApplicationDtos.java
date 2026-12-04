package com.jobtrail.application;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import org.springframework.data.domain.Page;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public final class ApplicationDtos {

    private ApplicationDtos() {
    }

    /** Body of POST /api/applications. Only company and title are required. */
    public record CreateApplicationRequest(
            @NotBlank @Size(max = 200) String company,
            @NotBlank @Size(max = 200) String title,
            @Size(max = 200) String location,
            @Size(max = 2048) String url,
            Source source,
            ApplicationStatus status,
            @Size(max = 100) String salary,
            @Size(max = 10_000) String notes,
            LocalDate appliedOn,
            LocalDate followUpOn) {
    }

    /**
     * Body of PATCH /api/applications/{id}. Every field is optional: null means "leave it alone".
     * To clear a text field, send an empty string. Status changes go through /status instead,
     * so the history table is always written.
     */
    public record UpdateApplicationRequest(
            @Size(min = 1, max = 200) String company,
            @Size(min = 1, max = 200) String title,
            @Size(max = 200) String location,
            @Size(max = 2048) String url,
            Source source,
            @Size(max = 100) String salary,
            @Size(max = 10_000) String notes,
            LocalDate appliedOn,
            LocalDate followUpOn,
            Boolean clearAppliedOn,
            Boolean clearFollowUpOn) {
    }

    public record StatusUpdateRequest(@NotNull ApplicationStatus status) {
    }

    public record ApplicationDto(
            Long id, String company, String title, String location, String url, Source source,
            ApplicationStatus status, String salary, String notes, LocalDate appliedOn, LocalDate followUpOn,
            Instant createdAt, Instant updatedAt) {

        static ApplicationDto from(JobApplication a) {
            return new ApplicationDto(a.getId(), a.getCompany(), a.getTitle(), a.getLocation(), a.getUrl(),
                    a.getSource(), a.getStatus(), a.getSalary(), a.getNotes(), a.getAppliedOn(),
                    a.getFollowUpOn(), a.getCreatedAt(), a.getUpdatedAt());
        }
    }

    public record StatusChangeDto(ApplicationStatus fromStatus, ApplicationStatus toStatus, Instant changedAt) {
        static StatusChangeDto from(StatusChange c) {
            return new StatusChangeDto(c.getFromStatus(), c.getToStatus(), c.getChangedAt());
        }
    }

    /** A simple, stable JSON shape for one page of results. */
    public record PageResponse<T>(List<T> content, int page, int size, long totalElements, int totalPages) {
        static <T> PageResponse<T> from(Page<T> p) {
            return new PageResponse<>(p.getContent(), p.getNumber(), p.getSize(), p.getTotalElements(),
                    p.getTotalPages());
        }
    }
}
