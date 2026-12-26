package com.example.project_management_backend.common.mail;

import com.example.project_management_backend.common.resilience.CircuitBreaker;
import jakarta.mail.SendFailedException;
import java.time.Clock;
import java.time.Duration;
import java.util.Optional;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

@Service
public class SmtpMailService implements MailService {

    private final ObjectProvider<JavaMailSender> sender;
    private final String host;
    private final String password;
    private final String from;
    private final CircuitBreaker breaker;

    public SmtpMailService(ObjectProvider<JavaMailSender> sender,
            @Value("${spring.mail.host:}") String host, @Value("${spring.mail.password:}") String password,
            @Value("${app.mail.from:}") String from,
            @Value("${app.circuit-breaker.email.max-failures}") int maxFailures,
            @Value("${app.circuit-breaker.email.pause}") Duration pause) {
        this.sender = sender;
        this.host = host;
        this.password = password;
        this.from = from;
        this.breaker = new CircuitBreaker("email", maxFailures, pause, Clock.systemUTC());
    }

    @Override
    public boolean isConfigured() {
        return !host.isBlank() && !password.isBlank() && !from.isBlank();
    }

    @Override
    public Optional<Duration> pausedFor() {
        return breaker.pausedFor();
    }

    @Override
    public void send(String to, String subject, String text) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(from);
        message.setTo(to);
        message.setSubject(subject);
        message.setText(text);
        if (!breaker.tryStart()) {
            throw new MailServerPausedException();
        }
        try {
            sender.getObject().send(message);
            breaker.succeeded();
        } catch (MailException e) {
            if (isAddressRefused(e)) {
                breaker.succeeded(); // the server answered, only this address is wrong
            } else {
                breaker.failed();
            }
            throw e;
        }
    }

    private static boolean isAddressRefused(MailException e) {
        return e instanceof MailSendException failed && failed.getFailedMessages().values().stream()
                .anyMatch(cause -> cause instanceof SendFailedException refused
                        && refused.getInvalidAddresses() != null && refused.getInvalidAddresses().length > 0);
    }
}
