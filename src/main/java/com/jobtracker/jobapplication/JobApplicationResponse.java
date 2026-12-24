package com.jobtracker.jobapplication;

import java.time.Instant;
import java.time.LocalDate;

public record JobApplicationResponse(
        Long id,
        String company,
        String role,
        ApplicationStatus status,
        LocalDate appliedOn,
        String jobUrl,
        String notes,
        Instant createdAt,
        Instant updatedAt) {

    static JobApplicationResponse from(JobApplication application) {
        return new JobApplicationResponse(
                application.getId(),
                application.getCompany(),
                application.getRole(),
                application.getStatus(),
                application.getAppliedOn(),
                application.getJobUrl(),
                application.getNotes(),
                application.getCreatedAt(),
                application.getUpdatedAt());
    }
}
