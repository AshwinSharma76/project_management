package com.example.project_management_backend.common.mail;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import jakarta.mail.Address;
import jakarta.mail.SendFailedException;
import jakarta.mail.internet.InternetAddress;
import java.time.Duration;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.MailAuthenticationException;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

class SmtpMailServiceTest {

    private final JavaMailSender server = mock(JavaMailSender.class);
    private MailService mail;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        ObjectProvider<JavaMailSender> provider = mock(ObjectProvider.class);
        when(provider.getObject()).thenReturn(server);
        mail = new SmtpMailService(provider, "host", "password", "from@example.com", 2, Duration.ofMinutes(1));
    }

    private void send() {
        mail.send("to@example.com", "Subject", "Text");
    }

    @Test
    void aBrokenServerIsLeftAlone() {
        doThrow(new MailAuthenticationException("wrong password")).when(server).send(any(SimpleMailMessage.class));
        assertThatThrownBy(this::send).isInstanceOf(MailAuthenticationException.class);
        assertThat(mail.pausedFor()).isEmpty();
        assertThatThrownBy(this::send).isInstanceOf(MailAuthenticationException.class);
        assertThat(mail.pausedFor()).isPresent();
        assertThatThrownBy(this::send).isInstanceOf(MailServerPausedException.class);
        verify(server, times(2)).send(any(SimpleMailMessage.class));
    }

    @Test
    void aWrongAddressSaysNothingAboutTheServer() throws Exception {
        SendFailedException refused = new SendFailedException("no such user", null, new Address[0], new Address[0],
                new Address[] {new InternetAddress("to@example.com")});
        doThrow(new MailSendException(Map.of("message", refused))).when(server).send(any(SimpleMailMessage.class));
        for (int i = 0; i < 5; i++) {
            assertThatThrownBy(this::send).isInstanceOf(MailSendException.class);
        }
        assertThat(mail.pausedFor()).isEmpty();
    }
}
