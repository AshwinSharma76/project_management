package com.example.project_management_backend.common.mail;

import java.time.Duration;
import java.util.Optional;

/** Sends plain text emails through the SMTP server of the spring.mail properties. */
public interface MailService {

    /** False while the SMTP server, its password or the sender is missing. */
    boolean isConfigured();

    /** @return how long no email is tried, because the mail server keeps failing; usually empty */
    Optional<Duration> pausedFor();

    /** @throws org.springframework.mail.MailException when the server does not take the email */
    void send(String to, String subject, String text);
}
