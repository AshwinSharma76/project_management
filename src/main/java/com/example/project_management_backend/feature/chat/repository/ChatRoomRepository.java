package com.example.project_management_backend.feature.chat.repository;

import com.example.project_management_backend.feature.chat.entity.ChatRoom;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ChatRoomRepository extends JpaRepository<ChatRoom, Long> {

    /** Lets everything that changes a chat happen one after the other, so messages appear in the order of their ids. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r.id from ChatRoom r where r.id = :id")
    Optional<Long> lock(@Param("id") Long id);

    /** Does nothing when the room exists. */
    @Modifying
    @Query(value = "insert into chat_rooms (type, project_id) values ('PROJECT', :projectId) "
            + "on conflict (project_id) do nothing", nativeQuery = true)
    void addForProject(@Param("projectId") Long projectId);

    @Query("select r.id from ChatRoom r where r.project.id = :projectId")
    Optional<Long> findIdOfProject(@Param("projectId") Long projectId);

    /** Does nothing when the two have a chat already. */
    @Modifying
    @Query(value = "insert into chat_rooms (type, direct_key) values ('DIRECT', :key) "
            + "on conflict (direct_key) do nothing", nativeQuery = true)
    void addDirect(@Param("key") String key);

    @Query(value = "select id from chat_rooms where direct_key = :key", nativeQuery = true)
    Long findIdOfDirect(@Param("key") String key);

    @Modifying
    @Query(value = "update chat_rooms set last_message_id = :messageId, last_message_at = :at where id = :id",
            nativeQuery = true)
    void setLastMessage(@Param("id") Long id, @Param("messageId") Long messageId, @Param("at") Instant at);

    @Modifying
    @Query(value = "delete from chat_rooms where id = :id", nativeQuery = true)
    void remove(@Param("id") Long id);
}
