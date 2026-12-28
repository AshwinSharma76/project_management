package com.example.project_management_backend.feature.chat.repository;

import com.example.project_management_backend.feature.chat.entity.ChatMessage;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ChatMessageRepository extends JpaRepository<ChatMessage, Long> {

    /** What the user can see: not older than their membership and not deleted for them. */
    String VISIBLE = "select m.id from chat_messages m where m.room_id = :roomId "
            + "and m.id > :after and m.id < :before and not exists (select 1 from chat_hidden_messages h "
            + "where h.message_id = m.id and h.user_id = :userId) ";

    @Query(value = VISIBLE + "order by m.id desc limit :limit", nativeQuery = true)
    List<Long> findNewest(@Param("roomId") Long roomId, @Param("userId") Long userId, @Param("after") long after,
            @Param("before") long before, @Param("limit") int limit);

    @Query(value = VISIBLE + "order by m.id limit :limit", nativeQuery = true)
    List<Long> findOldest(@Param("roomId") Long roomId, @Param("userId") Long userId, @Param("after") long after,
            @Param("before") long before, @Param("limit") int limit);

    @EntityGraph(attributePaths = {"author", "author.role", "replyTo", "replyTo.author", "replyTo.author.role"})
    List<ChatMessage> findByIdInOrderById(Collection<Long> ids);

    @Query("select m.roomId from ChatMessage m where m.id = :id")
    Optional<Long> findRoomId(@Param("id") Long id);

    /** Does nothing when it is hidden already. */
    @Modifying
    @Query(value = "insert into chat_hidden_messages (message_id, user_id) values (:id, :userId) "
            + "on conflict do nothing", nativeQuery = true)
    void hide(@Param("id") Long id, @Param("userId") Long userId);
}
