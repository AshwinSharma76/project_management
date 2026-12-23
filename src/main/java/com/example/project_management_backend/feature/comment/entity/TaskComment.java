package com.example.project_management_backend.feature.comment.entity;

import com.example.project_management_backend.feature.task.entity.Task;
import com.example.project_management_backend.feature.user.entity.User;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.BatchSize;
import org.hibernate.annotations.CreationTimestamp;

@Entity
@Table(name = "task_comments")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class TaskComment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "task_id")
    private Task task;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "author_id")
    private User author;

    @Column(nullable = false, length = 2000)
    private String text;

    /** The first comment of the thread; null for that one. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "parent_id", updatable = false)
    private TaskComment parent;

    @ManyToMany
    @BatchSize(size = 100)
    @JoinTable(name = "comment_mentions", joinColumns = @JoinColumn(name = "comment_id"),
            inverseJoinColumns = @JoinColumn(name = "user_id"))
    private Set<User> mentions = new HashSet<>();

    /** Everybody who was ever told about being mentioned here. */
    @ElementCollection
    @CollectionTable(name = "comment_told", joinColumns = @JoinColumn(name = "comment_id"))
    @Column(name = "user_id", nullable = false)
    private Set<Long> toldUserIds = new HashSet<>();

    private Instant editedAt;

    /** Set when it was deleted. The row stays, because answers may belong to it. */
    private Instant deletedAt;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    public TaskComment(Task task, User author, String text) {
        this.task = task;
        this.author = author;
        this.text = text;
    }

    public void setParent(TaskComment parent) {
        this.parent = parent;
    }

    public void setMentions(Collection<User> users) {
        mentions.retainAll(users);
        mentions.addAll(users);
    }

    /** @return false when the user was already told about a mention in this comment */
    public boolean markTold(User user) {
        return toldUserIds.add(user.getId());
    }

    public void edit(String text) {
        this.text = text;
        this.editedAt = Instant.now();
    }

    /** Nothing of the content is kept. */
    public void delete() {
        this.text = "";
        this.mentions.clear();
        this.deletedAt = Instant.now();
    }
}
