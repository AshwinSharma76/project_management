package com.example.project_management_backend.feature.comment.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CommentRequest(@NotBlank @Size(max = 2000) String text) {

    public CommentRequest {
        text = text == null ? null : text.trim();
    }
}
