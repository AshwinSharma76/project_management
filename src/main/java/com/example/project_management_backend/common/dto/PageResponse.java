package com.example.project_management_backend.common.dto;

import java.util.List;
import org.springframework.data.domain.Page;

/**
 * The one shape for every paged list.
 *
 * @param page number of this page, starting at 0
 */
public record PageResponse<T>(List<T> items, int page, int size, long totalItems, int totalPages) {

    /** Keeps page * size inside the int range that the database query needs. */
    public static final int MAX_PAGE = 1_000_000;

    public static <T> PageResponse<T> from(Page<T> page) {
        return new PageResponse<>(page.getContent(), page.getNumber(), page.getSize(),
                page.getTotalElements(), page.getTotalPages());
    }
}
