package com.example.project_management_backend.common.mail;

import org.springframework.mail.MailException;

/** The mail server failed several times in a row, so this email was not even tried. */
public class MailServerPausedException extends MailException {

    public MailServerPausedException() {
        super("The mail server is not used for a moment because it keeps failing");
    }
}
