package com.example.project_management_backend.common.mail;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.mail.MailException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** Sends the emails of the {@link EmailOutbox}, outside of any transaction, because a mail server can be slow. */
@Slf4j
@Component
@RequiredArgsConstructor
public class EmailDispatcher {

    /** After so many failures in a row the mail server itself has a problem. */
    private static final int MAX_FAILURES = 3;

    private final EmailOutbox outbox;
    private final MailService mailService;
    private final AtomicBoolean waiting = new AtomicBoolean();
    private final ExecutorService executor = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "email-sender");
        thread.setDaemon(true);
        return thread;
    });

    /** In the background, as soon as the transaction of the caller is committed. */
    public void sendAfterCommit() {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                if (waiting.compareAndSet(false, true)) {
                    executor.execute(() -> {
                        waiting.set(false);
                        sendWaiting();
                    });
                }
            }
        });
    }

    /** Sends everything that is due. What fails is tried again by a later call. */
    public void sendWaiting() {
        if (!mailService.isConfigured()) {
            return;
        }
        try {
            int failures = 0;
            List<EmailOutbox.Email> emails = outbox.take();
            while (!emails.isEmpty()) {
                for (EmailOutbox.Email email : emails) {
                    if (failures >= MAX_FAILURES) {
                        outbox.giveBack(email.id());
                    } else {
                        failures = send(email) ? 0 : failures + 1;
                    }
                }
                if (failures >= MAX_FAILURES) {
                    return;
                }
                emails = outbox.take();
            }
        } catch (RuntimeException e) {
            log.error("Emails could not be processed", e);
        }
    }

    private boolean send(EmailOutbox.Email email) {
        try {
            mailService.send(email.to(), email.subject(), email.text());
            outbox.remove(email.id());
            log.info("Email sent: id={}", email.id());
            return true;
        } catch (MailException e) {
            boolean last = email.attempt() >= EmailOutbox.MAX_ATTEMPTS;
            log.warn("Email not sent: id={}, attempt={}, givenUp={}, reason={}",
                    email.id(), email.attempt(), last, e.getClass().getSimpleName());
            if (last) {
                outbox.remove(email.id());
            }
            return false;
        }
    }
}
