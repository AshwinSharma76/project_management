package com.example.project_management_backend.feature.job.service;

import java.time.LocalDate;

/** Work that nobody asks for. */
public interface JobService {

    /** Does what is due and nothing else, so it can be called at any time and as often as wanted. */
    void runDue();

    /**
     * Reminds of the open tasks that are due soon, as many days before as the assignee wants, and tells who has to
     * know about the late ones. Once for each due date.
     */
    void sendReminders(LocalDate today);
}
