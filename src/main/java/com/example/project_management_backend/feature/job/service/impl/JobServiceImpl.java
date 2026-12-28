package com.example.project_management_backend.feature.job.service.impl;

import com.example.project_management_backend.common.mail.EmailDispatcher;
import com.example.project_management_backend.feature.job.service.JobService;
import com.example.project_management_backend.feature.notification.service.NotificationPreferenceService;
import com.example.project_management_backend.feature.notification.service.NotificationService;
import com.example.project_management_backend.feature.task.repository.TaskRepository;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

@Slf4j
@Service
public class JobServiceImpl implements JobService {

    private final JdbcTemplate jdbc;
    private final TransactionTemplate transaction;
    private final TaskRepository taskRepository;
    private final NotificationService notificationService;
    private final EmailDispatcher emailDispatcher;
    private final ZoneId zone;
    private final LocalTime reminderTime;
    /** Saves asking the database again on the same day. */
    private volatile LocalDate remindedOn;

    public JobServiceImpl(JdbcTemplate jdbc, TransactionTemplate transaction, TaskRepository taskRepository,
            NotificationService notificationService, EmailDispatcher emailDispatcher,
            @Value("${app.time-zone}") ZoneId zone, @Value("${app.jobs.reminder-time}") String reminderTime) {
        this.jdbc = jdbc;
        this.transaction = transaction;
        this.taskRepository = taskRepository;
        this.notificationService = notificationService;
        this.emailDispatcher = emailDispatcher;
        this.zone = zone;
        this.reminderTime = LocalTime.parse(reminderTime);
    }

    @Override
    public void runDue() {
        LocalDate today = LocalDate.now(zone);
        if (!today.equals(remindedOn) && !LocalTime.now(zone).isBefore(reminderTime)) {
            sendReminders(today);
            remindedOn = today;
        }
        emailDispatcher.sendWaiting();
    }

    @Override
    public void sendReminders(LocalDate today) {
        transaction.executeWithoutResult(status -> {
            // Only the first of several running instances gets the day
            if (jdbc.update("insert into job_runs (name, last_run) values ('task-reminders', ?) on conflict (name) "
                    + "do update set last_run = excluded.last_run where job_runs.last_run < excluded.last_run",
                    today) == 0) {
                return;
            }
            List<Long> ids = jdbc.queryForList("update tasks t set reminded_for = t.due_date from projects p "
                    + "where p.id = t.project_id and not p.archived and t.status <> 'DONE' "
                    + "and t.assignee_id is not null and t.due_date >= ? and t.due_date <= cast(? as date) + coalesce("
                    + "(select s.task_reminder_days from notification_settings s where s.user_id = t.assignee_id), ?) "
                    + "and t.reminded_for is distinct from t.due_date returning t.id",
                    Long.class, today, today, NotificationPreferenceService.USUAL_REMINDER_DAYS);
            List<Long> late = jdbc.queryForList("update tasks t set overdue_told_for = t.due_date from projects p "
                    + "where p.id = t.project_id and not p.archived and t.status <> 'DONE' "
                    + "and t.assignee_id is not null and t.due_date < ? "
                    + "and t.overdue_told_for is distinct from t.due_date returning t.id", Long.class, today);
            if (!ids.isEmpty()) {
                notificationService.tasksDueSoon(taskRepository.findWithAssigneeByIdIn(ids));
            }
            if (!late.isEmpty()) {
                notificationService.tasksOverdue(taskRepository.findWithAssigneeByIdIn(late));
            }
            log.info("Task reminders sent: date={}, dueSoon={}, late={}", today, ids.size(), late.size());
        });
    }
}
