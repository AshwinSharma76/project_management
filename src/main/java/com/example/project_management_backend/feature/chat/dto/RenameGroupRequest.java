package com.example.project_management_backend.feature.chat.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RenameGroupRequest(@NotBlank @Size(max = 100) String name) {

    public RenameGroupRequest {
        name = name == null ? null : name.strip();
    }
}
