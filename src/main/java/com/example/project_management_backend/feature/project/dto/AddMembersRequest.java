package com.example.project_management_backend.feature.project.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.Set;

public record AddMembersRequest(@NotEmpty @Size(max = 100) Set<@NotNull Long> userIds) {
}
