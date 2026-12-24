package com.jobtracker.jobapplication;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

/** Body of both create and update. Update replaces the whole record, so the same rules apply. */
public record JobApplicationRequest(
        @NotBlank @Size(max = 120) String company,
        @NotBlank @Size(max = 120) String role,
        @NotNull ApplicationStatus status,
        @NotNull @PastOrPresent LocalDate appliedOn,
        @Size(max = 500) @Pattern(regexp = "https?://\\S+", message = "must be an http or https URL") String jobUrl,
        @Size(max = 2000) String notes) {
}
