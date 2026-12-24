package com.jobtracker.jobapplication;

import java.util.List;
import org.springframework.data.domain.Page;

/** Our own page shape, so the JSON does not change when Spring Data's classes do. */
public record PageResponse<T>(List<T> items, int page, int size, long totalItems, int totalPages) {

    static <T> PageResponse<T> from(Page<T> page) {
        return new PageResponse<>(
                page.getContent(), page.getNumber(), page.getSize(), page.getTotalElements(), page.getTotalPages());
    }
}
