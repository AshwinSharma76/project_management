package com.example.project_management_backend.feature.comment.controller;

import com.example.project_management_backend.common.dto.ApiResponse;
import com.example.project_management_backend.common.dto.ListQuery;
import com.example.project_management_backend.common.dto.PageResponse;
import com.example.project_management_backend.feature.comment.dto.AddCommentRequest;
import com.example.project_management_backend.feature.comment.dto.CommentRequest;
import com.example.project_management_backend.feature.comment.dto.CommentResponse;
import com.example.project_management_backend.feature.comment.service.CommentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Comments", description = "Discussion on a task")
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class CommentController {

    private final CommentService commentService;

    @Operation(summary = "Comment on a task, or answer a comment with parentId. Mentioned people are notified.")
    @PostMapping("/tasks/{taskId}/comments")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<CommentResponse> add(
            @PathVariable("taskId") Long taskId, @Valid @RequestBody AddCommentRequest request) {
        return ApiResponse.success("Comment added", commentService.add(taskId, request));
    }

    @Operation(summary = "List the comments of a task with their answers, oldest first. Paging counts threads. "
            + "Search looks in text and author. "
            + "Sort: createdAt, author.")
    @GetMapping("/tasks/{taskId}/comments")
    public ApiResponse<PageResponse<CommentResponse>> list(
            @PathVariable("taskId") Long taskId,
            @RequestParam(name = "search", required = false) String search,
            @RequestParam(name = "sort", required = false) String sort,
            @RequestParam(name = "page", defaultValue = "0") @Min(0) @Max(PageResponse.MAX_PAGE) int page,
            @RequestParam(name = "size", defaultValue = "20") @Min(1) @Max(100) int size) {
        return ApiResponse.success("Comments fetched",
                commentService.list(taskId, new ListQuery(search, sort, page, size)));
    }

    @Operation(summary = "Edit your comment. Replaces text and mentions; only newly mentioned people are notified.")
    @PutMapping("/comments/{id}")
    public ApiResponse<CommentResponse> edit(
            @PathVariable("id") Long id, @Valid @RequestBody CommentRequest request) {
        return ApiResponse.success("Comment updated", commentService.edit(id, request));
    }

    @Operation(summary = "Delete your comment. While it has answers it stays in the list without text.")
    @DeleteMapping("/comments/{id}")
    public ApiResponse<Void> delete(@PathVariable("id") Long id) {
        commentService.delete(id);
        return ApiResponse.success("Comment deleted", null);
    }
}
