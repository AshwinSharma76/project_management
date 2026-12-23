package com.example.project_management_backend.feature.job.controller;

import com.example.project_management_backend.common.dto.ApiResponse;
import com.example.project_management_backend.feature.job.service.JobService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Jobs", description = "Called by the scheduler of the hosting")
@RestController
@RequiredArgsConstructor
public class JobController {

    public static final String PATH = "/api/v1/jobs/daily";

    private final JobService jobService;

    @Operation(summary = "Send due reminders and waiting emails. Needs no token: it only does what is due anyway.")
    @SecurityRequirements
    @GetMapping(PATH)
    public ApiResponse<Void> daily() {
        jobService.runDue();
        return ApiResponse.success("Jobs done", null);
    }
}
