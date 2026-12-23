package com.example.project_management_backend.common.mail;

/** Sends plain text emails through the SMTP server of the spring.mail properties. */
public interface MailService {

    /** False while the SMTP server, its password or the sender is missing. */
    boolean isConfigured();

    /** @throws org.springframework.mail.MailException when the server does not take the email */
    void send(String to, String subject, String text);
}
