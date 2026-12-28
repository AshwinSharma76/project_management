package com.example.project_management_backend.feature.chat.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.Set;

public record AddMembersRequest(@NotEmpty @Size(max = 199) Set<@NotNull Long> userIds) {
}
