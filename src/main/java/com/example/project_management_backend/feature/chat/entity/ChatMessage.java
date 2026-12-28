package com.example.project_management_backend.feature.chat.entity;

import com.example.project_management_backend.feature.user.entity.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;

@Entity
@Table(name = "chat_messages")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ChatMessage {

    private static final int PREVIEW_LENGTH = 200;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, updatable = false)
    private Long roomId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "author_id", updatable = false)
    private User author;

    /** Null when it was deleted for everyone. */
    @Column(length = 4000)
    private String text;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reply_to_id", updatable = false)
    private ChatMessage replyTo;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    /** "@all". Single people are in chat_mentions. */
    @Column(nullable = false)
    private boolean mentionAll;

    private Instant editedAt;

    private Instant deletedAt;

    private Long deletedBy;

    public ChatMessage(Long roomId, User author, String text, ChatMessage replyTo, boolean mentionAll) {
        this.roomId = roomId;
        this.author = author;
        this.text = text;
        this.replyTo = replyTo;
        this.mentionAll = mentionAll;
    }

    public boolean isDeleted() {
        return deletedAt != null;
    }

    public boolean isBy(Long userId) {
        return author.getId().equals(userId);
    }

    /** The beginning of the text; never cuts an emoji in two. Null when it was deleted. */
    public String preview() {
        return text == null || text.codePointCount(0, text.length()) <= PREVIEW_LENGTH ? text
                : text.substring(0, text.offsetByCodePoints(0, PREVIEW_LENGTH));
    }

    public void edit(String text, boolean mentionAll) {
        this.text = text;
        this.mentionAll = mentionAll;
        this.editedAt = Instant.now();
    }

    /** The text is gone for good. */
    public void delete(Long userId) {
        this.text = null;
        this.mentionAll = false;
        this.deletedAt = Instant.now();
        this.deletedBy = userId;
    }
}
