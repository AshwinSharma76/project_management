package com.example.project_management_backend.feature.job.service;

import java.util.concurrent.TimeUnit;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** While the application is awake. The daily call of the hosting (vercel.json) covers the days when nobody uses it. */
@Slf4j
@Component
@EnableScheduling
@RequiredArgsConstructor
@ConditionalOnProperty("app.jobs.enabled")
public class JobSchedule {

    private final JobService jobService;

    @Scheduled(initialDelay = 30, fixedDelay = 300, timeUnit = TimeUnit.SECONDS)
    public void run() {
        try {
            jobService.runDue();
        } catch (RuntimeException e) {
            log.error("Jobs failed, next try in 5 minutes", e);
        }
    }
}
