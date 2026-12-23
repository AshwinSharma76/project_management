package com.example.project_management_backend.common.mail;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

@Service
public class SmtpMailService implements MailService {

    private final ObjectProvider<JavaMailSender> sender;
    private final String host;
    private final String password;
    private final String from;

    public SmtpMailService(ObjectProvider<JavaMailSender> sender,
            @Value("${spring.mail.host:}") String host, @Value("${spring.mail.password:}") String password,
            @Value("${app.mail.from:}") String from) {
        this.sender = sender;
        this.host = host;
        this.password = password;
        this.from = from;
    }

    @Override
    public boolean isConfigured() {
        return !host.isBlank() && !password.isBlank() && !from.isBlank();
    }

    @Override
    public void send(String to, String subject, String text) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(from);
        message.setTo(to);
        message.setSubject(subject);
        message.setText(text);
        sender.getObject().send(message);
    }
}
