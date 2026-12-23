package com.example.project_management_backend.common.mail;

import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Emails that still have to be sent. They are written in the transaction that causes them, so none is lost when the
 * application stops, and none is sent for a change that was rolled back.
 */
@Component
@RequiredArgsConstructor
public class EmailOutbox {

    static final int MAX_ATTEMPTS = 5;
    private static final int BATCH = 10;

    private final JdbcTemplate jdbc;

    /** @param attempt 1 for the first one */
    public record Email(long id, String to, String subject, String text, int attempt) {
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void add(String to, String subject, String text) {
        jdbc.update("insert into email_outbox (recipient, subject, body) values (?, ?, ?)", to, subject, text);
    }

    /** Reserves some emails for the caller. One that is not removed is due again later, each time a little later. */
    @Transactional
    public List<Email> take() {
        return jdbc.query("update email_outbox set attempts = attempts + 1, "
                + "next_attempt_at = now() + (attempts + 1) * interval '10 minutes' where id in "
                + "(select id from email_outbox where next_attempt_at <= now() order by id limit ? "
                + "for update skip locked) returning id, recipient, subject, body, attempts",
                (rs, i) -> new Email(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getString(4), rs.getInt(5)),
                BATCH);
    }

    /** For an email that was taken but not tried: it is due again at once and loses no attempt. */
    @Transactional
    public void giveBack(long id) {
        jdbc.update("update email_outbox set attempts = attempts - 1, next_attempt_at = now() where id = ?", id);
    }

    @Transactional
    public void remove(long id) {
        jdbc.update("delete from email_outbox where id = ?", id);
    }
}
