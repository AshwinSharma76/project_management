package com.example.project_management_backend.common.dto;

import com.example.project_management_backend.common.util.SearchText;
import com.example.project_management_backend.common.util.SortFields;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

/**
 * What every list accepts.
 *
 * @param search part of a text, ignoring case; null for everything
 * @param sort "field", "field,asc" or "field,desc"; null for the usual order of the list
 * @param page number of the page, starting at 0
 */
public record ListQuery(String search, String sort, int page, int size) {

    /** Pattern for LIKE ... ESCAPE '!' on lower-case text. */
    public String pattern() {
        return SearchText.toLikePattern(search);
    }

    /** @param fields what this list can be sorted by */
    public Pageable pageable(SortFields fields) {
        return PageRequest.of(page, size, fields.parse(sort));
    }
}
