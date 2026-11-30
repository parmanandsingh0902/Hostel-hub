package com.hostelhub.service;

import com.hostelhub.dto.MessageResponse;
import com.hostelhub.dto.ReadReceiptEvent;
import com.hostelhub.dto.SendMessageRequest;
import com.hostelhub.dto.WebSocketMessagePayload;
import com.hostelhub.event.ConversationReadEvent;
import com.hostelhub.event.MessageCreatedEvent;
import com.hostelhub.exception.ConversationNotFoundException;
import com.hostelhub.exception.UnauthorizedConversationAccessException;
import com.hostelhub.exception.UserNotFoundException;
import com.hostelhub.model.*;
import com.hostelhub.repository.*;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

@Service
@Transactional
public class MessageService {

    private final MessageRepository messageRepository;
    private final ConversationRepository conversationRepository;
    private final ConversationParticipantRepository participantRepository;
    private final UserRepository userRepository;
    private final GroupMembershipRepository membershipRepository;
    private final ApplicationEventPublisher eventPublisher;

    public MessageService(MessageRepository messageRepository,
                          ConversationRepository conversationRepository,
                          ConversationParticipantRepository participantRepository,
                          UserRepository userRepository,
                          GroupMembershipRepository membershipRepository,
                          ApplicationEventPublisher eventPublisher) {
        this.messageRepository = messageRepository;
        this.conversationRepository = conversationRepository;
        this.participantRepository = participantRepository;
        this.userRepository = userRepository;
        this.membershipRepository = membershipRepository;
        this.eventPublisher = eventPublisher;
    }

    public MessageResponse sendMessage(Long conversationId, SendMessageRequest request, String currentUserEmail) {
        User sender = getUserByEmail(currentUserEmail);
        Conversation conversation = conversationRepository.findById(conversationId)
                .orElseThrow(() -> new ConversationNotFoundException("Conversation not found with ID: " + conversationId));

        validateAccess(conversation, sender);

        // Ensure sender is a participant (e.g. In case of newly joined group member)
        ConversationParticipant participant = participantRepository
                .findByConversationIdAndUserId(conversationId, sender.getId())
                .orElseGet(() -> {
                    ConversationParticipant newParticipant = new ConversationParticipant(null, conversation, sender, LocalDateTime.now(), LocalDateTime.now());
                    return participantRepository.save(newParticipant);
                });

        Message message = new Message();
        message.setConversation(conversation);
        message.setSender(sender);
        message.setContent(request.getContent());
        message.setCreatedAt(LocalDateTime.now());

        Message savedMessage = messageRepository.save(message);

        // Update conversation last activity timestamp
        conversation.setUpdatedAt(savedMessage.getCreatedAt());
        conversationRepository.save(conversation);

        // Update sender's last read timestamp
        participant.setLastReadAt(savedMessage.getCreatedAt());
        participantRepository.save(participant);

        MessageResponse response = mapToMessageResponse(savedMessage, true);
        WebSocketMessagePayload wsPayload = new WebSocketMessagePayload(
                savedMessage.getId(),
                conversationId,
                sender.getId(),
                sender.getName(),
                savedMessage.getContent(),
                savedMessage.getCreatedAt(),
                true
        );
        eventPublisher.publishEvent(new MessageCreatedEvent(conversationId, wsPayload));

        return response;
    }

    @Transactional(readOnly = true)
    public List<MessageResponse> getMessages(Long conversationId, String currentUserEmail) {
        User currentUser = getUserByEmail(currentUserEmail);
        Conversation conversation = conversationRepository.findById(conversationId)
                .orElseThrow(() -> new ConversationNotFoundException("Conversation not found with ID: " + conversationId));

        validateAccess(conversation, currentUser);

        Optional<ConversationParticipant> currentParticipant = participantRepository
                .findByConversationIdAndUserId(conversationId, currentUser.getId());
        LocalDateTime userLastRead = currentParticipant.map(ConversationParticipant::getLastReadAt).orElse(null);

        return messageRepository.findByConversationIdOrderByCreatedAtAsc(conversationId).stream()
                .map(msg -> {
                    boolean isRead = userLastRead != null && !msg.getCreatedAt().isAfter(userLastRead);
                    return mapToMessageResponse(msg, isRead);
                })
                .collect(Collectors.toList());
    }

    public void markConversationAsRead(Long conversationId, String currentUserEmail) {
        User currentUser = getUserByEmail(currentUserEmail);
        Conversation conversation = conversationRepository.findById(conversationId)
                .orElseThrow(() -> new ConversationNotFoundException("Conversation not found with ID: " + conversationId));

        validateAccess(conversation, currentUser);

        ConversationParticipant participant = participantRepository
                .findByConversationIdAndUserId(conversationId, currentUser.getId())
                .orElseGet(() -> {
                    ConversationParticipant newParticipant = new ConversationParticipant(null, conversation, currentUser, LocalDateTime.now(), LocalDateTime.now());
                    return participantRepository.save(newParticipant);
                });

        participant.setLastReadAt(LocalDateTime.now());
        ConversationParticipant savedParticipant = participantRepository.save(participant);

        ReadReceiptEvent readReceiptEvent = new ReadReceiptEvent(
                conversationId,
                currentUser.getId(),
                currentUser.getName(),
                savedParticipant.getLastReadAt()
        );
        eventPublisher.publishEvent(new ConversationReadEvent(conversationId, readReceiptEvent));
    }

    private void validateAccess(Conversation conversation, User user) {
        if (user.getRole() == Role.ADMIN) {
            return;
        }

        if (conversation.getType() == ConversationType.GROUP) {
            if (conversation.getHostelGroup() == null ||
                    !membershipRepository.existsByUserIdAndGroupId(user.getId(), conversation.getHostelGroup().getId())) {
                throw new UnauthorizedConversationAccessException("You must be an active member of the group to access its conversation");
            }
            return;
        }

        // For PRIVATE conversation
        boolean isParticipant = participantRepository.existsByConversationIdAndUserId(conversation.getId(), user.getId());
        if (!isParticipant) {
            throw new UnauthorizedConversationAccessException("You do not have permission to access this conversation");
        }
    }

    private User getUserByEmail(String email) {
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new UserNotFoundException("User not found with email: " + email));
    }

    private MessageResponse mapToMessageResponse(Message message, boolean isRead) {
        return new MessageResponse(
                message.getId(),
                message.getConversation().getId(),
                message.getSender().getId(),
                message.getSender().getName(),
                message.getSender().getEmail(),
                message.getContent(),
                message.getCreatedAt(),
                isRead
        );
    }
}
