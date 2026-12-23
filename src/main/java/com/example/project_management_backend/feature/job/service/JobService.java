package com.example.project_management_backend.feature.job.service;

import java.time.LocalDate;

/** Work that nobody asks for. */
public interface JobService {

    /** Does what is due and nothing else, so it can be called at any time and as often as wanted. */
    void runDue();

    /** Reminds of the open tasks that are due on this day or the next, of each due date once. */
    void sendReminders(LocalDate today);
}
