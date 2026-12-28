package com.example.project_management_backend.feature.chat.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.Set;

/** @param userIds everybody except yourself */
public record GroupRequest(@NotBlank @Size(max = 100) String name,
        @NotEmpty @Size(max = 199) Set<@NotNull Long> userIds) {

    public GroupRequest {
        name = name == null ? null : name.strip();
    }
}
