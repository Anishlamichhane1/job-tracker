package com.jobtrail.application;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.io.Writer;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.jobtrail.application.ApplicationDtos.ApplicationDto;
import com.jobtrail.application.ApplicationDtos.CreateApplicationRequest;
import com.jobtrail.application.ApplicationDtos.PageResponse;
import com.jobtrail.application.ApplicationDtos.StatusChangeDto;
import com.jobtrail.application.ApplicationDtos.UpdateApplicationRequest;
import com.jobtrail.common.ConflictException;
import com.jobtrail.common.NotFoundException;
import com.jobtrail.config.JobTrailProperties;

/**
 * All the business rules for job applications live here. Every public method takes the
 * caller's userId (from the JWT) and only ever touches that user's rows.
 */
@Service
public class ApplicationService {

    /** Statuses where you're still waiting to hear back, so a follow-up makes sense. */
    static final List<ApplicationStatus> FOLLOW_UP_STATUSES =
            List.of(ApplicationStatus.APPLIED, ApplicationStatus.INTERVIEWING);

    private final JobApplicationRepository applications;
    private final StatusChangeRepository statusChanges;
    private final Clock clock;
    private final int followUpDays;

    public ApplicationService(JobApplicationRepository applications, StatusChangeRepository statusChanges,
            Clock clock, JobTrailProperties props) {
        this.applications = applications;
        this.statusChanges = statusChanges;
        this.clock = clock;
        this.followUpDays = props.followUpDays() > 0 ? props.followUpDays() : 7;
    }

    @Transactional(readOnly = true)
    public PageResponse<ApplicationDto> list(Long userId, ApplicationStatus status, String q, Pageable pageable) {
        Specification<JobApplication> spec = ApplicationSpecs.ownedBy(userId);
        if (status != null) {
            spec = spec.and(ApplicationSpecs.hasStatus(status));
        }
        if (q != null && !q.isBlank()) {
            spec = spec.and(ApplicationSpecs.matches(q.trim()));
        }
        // Stable order: newest first unless the caller asked for something else.
        if (pageable.getSort().isUnsorted()) {
            pageable = org.springframework.data.domain.PageRequest.of(
                    pageable.getPageNumber(), pageable.getPageSize(), Sort.by(Sort.Direction.DESC, "createdAt", "id"));
        }
        Page<ApplicationDto> page = applications.findAll(spec, pageable).map(ApplicationDto::from);
        return PageResponse.from(page);
    }

    @Transactional(readOnly = true)
    public ApplicationDto get(Long userId, Long id) {
        return ApplicationDto.from(find(userId, id));
    }

    @Transactional
    public ApplicationDto create(Long userId, CreateApplicationRequest req) {
        String url = UrlNormalizer.normalize(req.url());
        ensureUrlIsNew(userId, url, null);

        JobApplication app = new JobApplication(userId);
        app.setCompany(req.company().trim());
        app.setTitle(req.title().trim());
        app.setLocation(blankToNull(req.location()));
        app.setUrl(url);
        app.setSource(req.source() != null ? req.source() : guessSource(url));
        app.setSalary(blankToNull(req.salary()));
        app.setNotes(blankToNull(req.notes()));
        app.setAppliedOn(req.appliedOn());
        app.setFollowUpOn(req.followUpOn());

        ApplicationStatus status = req.status() != null ? req.status() : ApplicationStatus.SAVED;
        app.setStatus(status);
        applyStatusRules(app, status);

        app = applications.save(app);
        // The first history row has fromStatus = null: "created as SAVED/APPLIED/...".
        statusChanges.save(new StatusChange(app.getId(), null, status, Instant.now(clock)));
        return ApplicationDto.from(app);
    }

    @Transactional
    public ApplicationDto update(Long userId, Long id, UpdateApplicationRequest req) {
        JobApplication app = find(userId, id);
        if (req.company() != null) app.setCompany(req.company().trim());
        if (req.title() != null) app.setTitle(req.title().trim());
        if (req.location() != null) app.setLocation(blankToNull(req.location()));
        if (req.url() != null) {
            String url = UrlNormalizer.normalize(req.url());
            ensureUrlIsNew(userId, url, app.getId());
            app.setUrl(url);
        }
        if (req.source() != null) app.setSource(req.source());
        if (req.salary() != null) app.setSalary(blankToNull(req.salary()));
        if (req.notes() != null) app.setNotes(blankToNull(req.notes()));
        if (req.appliedOn() != null) app.setAppliedOn(req.appliedOn());
        if (req.followUpOn() != null) app.setFollowUpOn(req.followUpOn());
        if (Boolean.TRUE.equals(req.clearAppliedOn())) app.setAppliedOn(null);
        if (Boolean.TRUE.equals(req.clearFollowUpOn())) app.setFollowUpOn(null);
        return ApplicationDto.from(applications.save(app));
    }

    /** Changes status and writes one history row. Setting the same status again does nothing. */
    @Transactional
    public ApplicationDto changeStatus(Long userId, Long id, ApplicationStatus newStatus) {
        JobApplication app = find(userId, id);
        ApplicationStatus old = app.getStatus();
        if (old == newStatus) {
            return ApplicationDto.from(app);
        }
        app.setStatus(newStatus);
        applyStatusRules(app, newStatus);
        app = applications.save(app);
        statusChanges.save(new StatusChange(app.getId(), old, newStatus, Instant.now(clock)));
        return ApplicationDto.from(app);
    }

    @Transactional
    public void delete(Long userId, Long id) {
        // Status history rows are removed by ON DELETE CASCADE in the database.
        applications.delete(find(userId, id));
    }

    @Transactional(readOnly = true)
    public List<StatusChangeDto> history(Long userId, Long id) {
        JobApplication app = find(userId, id);
        return statusChanges.findByApplicationIdOrderByChangedAtAscIdAsc(app.getId()).stream()
                .map(StatusChangeDto::from).toList();
    }

    @Transactional(readOnly = true)
    public List<ApplicationDto> followUpsDue(Long userId) {
        return applications.findByUserIdAndFollowUpOnLessThanEqualAndStatusInOrderByFollowUpOnAsc(
                userId, today(), FOLLOW_UP_STATUSES).stream().map(ApplicationDto::from).toList();
    }

    @Transactional(readOnly = true)
    public void exportCsv(Long userId, Writer out) {
        try {
            out.write("id,company,title,location,url,source,status,salary,applied_on,follow_up_on,notes\n");
            for (JobApplication a : applications.findAll(ApplicationSpecs.ownedBy(userId),
                    Sort.by("createdAt", "id"))) {
                out.write(String.join(",",
                        String.valueOf(a.getId()), csv(a.getCompany()), csv(a.getTitle()), csv(a.getLocation()),
                        csv(a.getUrl()), a.getSource().name(), a.getStatus().name(), csv(a.getSalary()),
                        a.getAppliedOn() == null ? "" : a.getAppliedOn().toString(),
                        a.getFollowUpOn() == null ? "" : a.getFollowUpOn().toString(),
                        csv(a.getNotes())));
                out.write("\n");
            }
            out.flush();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    // ---------- helpers ----------

    /**
     * Rules that run whenever an application gets a status:
     * APPLIED with no applied date -> today; APPLIED with no follow-up -> applied date + 7 days.
     */
    private void applyStatusRules(JobApplication app, ApplicationStatus status) {
        if (status == ApplicationStatus.APPLIED) {
            if (app.getAppliedOn() == null) {
                app.setAppliedOn(today());
            }
            if (app.getFollowUpOn() == null) {
                app.setFollowUpOn(app.getAppliedOn().plusDays(followUpDays));
            }
        }
    }

    /** Finds the row only if it belongs to this user. Someone else's row looks exactly like a missing one. */
    private JobApplication find(Long userId, Long id) {
        return applications.findByIdAndUserId(id, userId)
                .orElseThrow(() -> new NotFoundException("Application " + id + " not found"));
    }

    private void ensureUrlIsNew(Long userId, String url, Long currentId) {
        if (url == null) {
            return;
        }
        applications.findByUserIdAndUrl(userId, url)
                .filter(existing -> !Objects.equals(existing.getId(), currentId))
                .ifPresent(existing -> {
                    throw new ConflictException("You already saved this job", existing.getId());
                });
    }

    private LocalDate today() {
        return LocalDate.now(clock);
    }

    static Source guessSource(String url) {
        if (url == null) return Source.OTHER;
        String u = url.toLowerCase();
        if (u.contains("linkedin.com")) return Source.LINKEDIN;
        if (u.contains("indeed.com")) return Source.INDEED;
        if (u.contains("greenhouse.io")) return Source.GREENHOUSE;
        if (u.contains("lever.co")) return Source.LEVER;
        if (u.contains("myworkdayjobs.com") || u.contains("workday.com")) return Source.WORKDAY;
        if (u.contains("joinhandshake.com")) return Source.HANDSHAKE;
        return Source.OTHER;
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    /** Quote a CSV cell and neutralize formulas so Excel won't run "=..." from a job posting. */
    static String csv(String value) {
        if (value == null) return "";
        String v = value;
        if (!v.isEmpty() && "=+-@".indexOf(v.charAt(0)) >= 0) {
            v = "'" + v;
        }
        return "\"" + v.replace("\"", "\"\"") + "\"";
    }
}
