package com.hostelhub.repository;

import com.hostelhub.model.Conversation;
import com.hostelhub.model.ConversationType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface ConversationRepository extends JpaRepository<Conversation, Long> {

    Optional<Conversation> findByTypeAndHostelGroupId(ConversationType type, Long hostelGroupId);

    @Query("SELECT c FROM Conversation c " +
           "JOIN ConversationParticipant p1 ON c.id = p1.conversation.id " +
           "JOIN ConversationParticipant p2 ON c.id = p2.conversation.id " +
           "WHERE c.type = com.hostelhub.model.ConversationType.PRIVATE " +
           "AND p1.user.id = :user1Id AND p2.user.id = :user2Id")
    Optional<Conversation> findPrivateConversationBetweenUsers(@Param("user1Id") Long user1Id, @Param("user2Id") Long user2Id);
}
