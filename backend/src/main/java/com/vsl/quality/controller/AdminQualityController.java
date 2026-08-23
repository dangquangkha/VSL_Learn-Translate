package com.vsl.quality.controller;

import com.vsl.quality.dto.AdminClipDTO;
import com.vsl.quality.dto.QualityClipFilter;
import com.vsl.quality.dto.ReviewClipRequest;
import com.vsl.quality.service.AdminQualityService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.OffsetDateTime;

@RestController
@RequestMapping("/api/admin/clips")
public class AdminQualityController {

    private final AdminQualityService service;

    public AdminQualityController(AdminQualityService service) {
        this.service = service;
    }

    // EARS[FR-010]: ADMIN review queue with optional filters applied before pagination.
    @GetMapping
    public Page<AdminClipDTO> list(
            @RequestParam(defaultValue = "NEEDS_REVIEW") String status,
            @RequestParam(required = false) Long signId,
            @RequestParam(required = false) String participantCode,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
            OffsetDateTime from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
            OffsetDateTime to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        int safePage = Math.max(0, page);
        int safeSize = Math.max(1, Math.min(size, 100));
        PageRequest pageable = PageRequest.of(safePage, safeSize, Sort.by(
                Sort.Order.desc("createdAt"), Sort.Order.desc("id")));
        return service.list(new QualityClipFilter(status, signId, participantCode, from, to), pageable);
    }

    // EARS[FR-011, FR-027]: ADMIN may accept or reject only clips awaiting review.
    @PatchMapping("/{id}")
    public AdminClipDTO review(
            @PathVariable Long id,
            @RequestBody ReviewClipRequest request,
            Authentication authentication) {
        String reviewerId = authentication == null ? null : authentication.getName();
        return service.review(id, request.decision(), request.rejectionReason(), reviewerId);
    }
}
