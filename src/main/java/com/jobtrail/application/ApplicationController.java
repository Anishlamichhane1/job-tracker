package com.jobtrail.application;

import java.io.IOException;
import java.util.List;

import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.jobtrail.application.ApplicationDtos.ApplicationDto;
import com.jobtrail.application.ApplicationDtos.CreateApplicationRequest;
import com.jobtrail.application.ApplicationDtos.PageResponse;
import com.jobtrail.application.ApplicationDtos.StatusChangeDto;
import com.jobtrail.application.ApplicationDtos.StatusUpdateRequest;
import com.jobtrail.application.ApplicationDtos.UpdateApplicationRequest;

import io.swagger.v3.oas.annotations.Parameter;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;

/**
 * Thin HTTP layer: read the request, call the service, return the result.
 * The user id always comes from the JWT (@AuthenticationPrincipal), never from the request body.
 */
@RestController
@RequestMapping("/api/applications")
public class ApplicationController {

    private final ApplicationService service;

    public ApplicationController(ApplicationService service) {
        this.service = service;
    }

    @GetMapping
    public PageResponse<ApplicationDto> list(
            @Parameter(hidden = true) @AuthenticationPrincipal Long userId,
            @RequestParam(required = false) ApplicationStatus status,
            @RequestParam(required = false) String q,
            @PageableDefault(size = 20) Pageable pageable) {
        return service.list(userId, status, q, pageable);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApplicationDto create(@Parameter(hidden = true) @AuthenticationPrincipal Long userId,
            @Valid @RequestBody CreateApplicationRequest request) {
        return service.create(userId, request);
    }

    // These fixed paths are declared before "/{id}" mappings for readability;
    // Spring prefers exact matches over {id} anyway.
    @GetMapping("/follow-ups")
    public List<ApplicationDto> followUps(@Parameter(hidden = true) @AuthenticationPrincipal Long userId) {
        return service.followUpsDue(userId);
    }

    @GetMapping("/export.csv")
    public void exportCsv(@Parameter(hidden = true) @AuthenticationPrincipal Long userId,
            HttpServletResponse response) throws IOException {
        response.setContentType("text/csv; charset=UTF-8");
        response.setHeader("Content-Disposition", "attachment; filename=\"jobtrail-applications.csv\"");
        service.exportCsv(userId, response.getWriter());
    }

    @GetMapping("/{id}")
    public ApplicationDto get(@Parameter(hidden = true) @AuthenticationPrincipal Long userId,
            @PathVariable Long id) {
        return service.get(userId, id);
    }

    @PatchMapping("/{id}")
    public ApplicationDto update(@Parameter(hidden = true) @AuthenticationPrincipal Long userId,
            @PathVariable Long id, @Valid @RequestBody UpdateApplicationRequest request) {
        return service.update(userId, id, request);
    }

    @PatchMapping("/{id}/status")
    public ApplicationDto changeStatus(@Parameter(hidden = true) @AuthenticationPrincipal Long userId,
            @PathVariable Long id, @Valid @RequestBody StatusUpdateRequest request) {
        return service.changeStatus(userId, id, request.status());
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@Parameter(hidden = true) @AuthenticationPrincipal Long userId, @PathVariable Long id) {
        service.delete(userId, id);
    }

    @GetMapping("/{id}/history")
    public List<StatusChangeDto> history(@Parameter(hidden = true) @AuthenticationPrincipal Long userId,
            @PathVariable Long id) {
        return service.history(userId, id);
    }
}
