package com.example.project_management_backend.feature.chat.entity;

import com.example.project_management_backend.feature.chat.enums.ChatType;
import com.example.project_management_backend.feature.project.entity.Project;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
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

/** Members and the last message are only changed with the queries of the repositories. */
@Entity
@Table(name = "chat_rooms")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ChatRoom {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false, length = 20)
    private ChatType type;

    /** Only of a group. */
    @Column(length = 100)
    private String name;

    /** Only of the room of a project. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "project_id", updatable = false)
    private Project project;

    /** 0 before the first one. */
    @Column(nullable = false, insertable = false, updatable = false)
    private long lastMessageId;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    public static ChatRoom group(String name) {
        ChatRoom room = new ChatRoom();
        room.type = ChatType.GROUP;
        room.name = name;
        return room;
    }

    /** Null for a direct chat, which is called like the other person. */
    public String title() {
        return type == ChatType.PROJECT ? project.getName() : name;
    }

    public void rename(String name) {
        this.name = name;
    }
}
