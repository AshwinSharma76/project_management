package com.example.project_management_backend.feature.activity.dto;

import com.example.project_management_backend.feature.user.entity.User;
import java.util.List;
import java.util.Objects;

/**
 * One changed field. Values are kept as text, people by their name at that time.
 *
 * @param from null when there was no value before
 * @param to null when the value was removed
 */
public record Change(String field, String from, String to) {

    public static void compare(List<Change> changes, String field, Object from, Object to) {
        if (!Objects.equals(from, to)) {
            changes.add(new Change(field, from == null ? null : from.toString(), to == null ? null : to.toString()));
        }
    }

    public static void compareUsers(List<Change> changes, String field, User from, User to) {
        if (!Objects.equals(from == null ? null : from.getId(), to == null ? null : to.getId())) {
            changes.add(new Change(field, from == null ? null : from.getFullName(),
                    to == null ? null : to.getFullName()));
        }
    }

    /** Says that a long text changed, without keeping a copy of it. */
    public static void compareLongText(List<Change> changes, String field, String from, String to) {
        if (!Objects.equals(from, to)) {
            changes.add(new Change(field, null, null));
        }
    }
}
