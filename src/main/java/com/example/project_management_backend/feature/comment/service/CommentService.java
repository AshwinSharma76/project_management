package com.example.project_management_backend.feature.comment.service;

import com.example.project_management_backend.common.dto.ListQuery;
import com.example.project_management_backend.common.dto.PageResponse;
import com.example.project_management_backend.feature.comment.dto.AddCommentRequest;
import com.example.project_management_backend.feature.comment.dto.CommentRequest;
import com.example.project_management_backend.feature.comment.dto.CommentResponse;

public interface CommentService {

    CommentResponse add(Long taskId, AddCommentRequest request);

    /** Threads with their answers. */
    PageResponse<CommentResponse> list(Long taskId, ListQuery query);

    /** Own comments only. */
    CommentResponse edit(Long id, CommentRequest request);

    /** Own comments only. */
    void delete(Long id);
}
