package com.example.project_management_backend.feature.comment.service;

import com.example.project_management_backend.common.dto.PageResponse;
import com.example.project_management_backend.feature.comment.dto.CommentRequest;
import com.example.project_management_backend.feature.comment.dto.CommentResponse;

public interface CommentService {

    CommentResponse add(Long taskId, CommentRequest request);

    PageResponse<CommentResponse> list(Long taskId, int page, int size);
}
