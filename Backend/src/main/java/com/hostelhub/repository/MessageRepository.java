package com.hostelhub.repository;

import com.hostelhub.model.Message;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface MessageRepository extends JpaRepository<Message, Long> {

    List<Message> findByConversationIdOrderByCreatedAtAsc(Long conversationId);

    Optional<Message> findTopByConversationIdOrderByCreatedAtDesc(Long conversationId);

    long countByConversationIdAndCreatedAtAfterAndSenderIdNot(Long conversationId, LocalDateTime after, Long senderId);

    void deleteByConversationId(Long conversationId);
}
