package com.hostelhub.service;

import com.hostelhub.dto.ConversationParticipantResponse;
import com.hostelhub.dto.ConversationResponse;
import com.hostelhub.dto.ConversationSummaryResponse;
import com.hostelhub.exception.ConversationNotFoundException;
import com.hostelhub.exception.GroupNotFoundException;
import com.hostelhub.exception.UnauthorizedConversationAccessException;
import com.hostelhub.exception.UserNotFoundException;
import com.hostelhub.model.*;
import com.hostelhub.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

@Service
@Transactional
public class ConversationService {

    private final ConversationRepository conversationRepository;
    private final ConversationParticipantRepository participantRepository;
    private final MessageRepository messageRepository;
    private final UserRepository userRepository;
    private final HostelGroupRepository groupRepository;
    private final GroupMembershipRepository membershipRepository;

    public ConversationService(ConversationRepository conversationRepository,
                               ConversationParticipantRepository participantRepository,
                               MessageRepository messageRepository,
                               UserRepository userRepository,
                               HostelGroupRepository groupRepository,
                               GroupMembershipRepository membershipRepository) {
        this.conversationRepository = conversationRepository;
        this.participantRepository = participantRepository;
        this.messageRepository = messageRepository;
        this.userRepository = userRepository;
        this.groupRepository = groupRepository;
        this.membershipRepository = membershipRepository;
    }

    public ConversationResponse createOrGetPrivateConversation(Long recipientId, String currentUserEmail) {
        User currentUser = getUserByEmail(currentUserEmail);
        User recipient = userRepository.findById(recipientId)
                .orElseThrow(() -> new UserNotFoundException("Recipient user not found with ID: " + recipientId));

        if (currentUser.getId().equals(recipient.getId())) {
            throw new IllegalArgumentException("Cannot start a private conversation with yourself");
        }

        // Check if a private conversation already exists between these two users (order-independent)
        Optional<Conversation> existing = conversationRepository.findPrivateConversationBetweenUsers(currentUser.getId(), recipient.getId());
        if (existing.isEmpty()) {
            existing = conversationRepository.findPrivateConversationBetweenUsers(recipient.getId(), currentUser.getId());
        }

        if (existing.isPresent()) {
            return mapToConversationResponse(existing.get());
        }

        // Create new private conversation
        Conversation conversation = new Conversation();
        conversation.setType(ConversationType.PRIVATE);
        conversation.setCreatedAt(LocalDateTime.now());
        conversation.setUpdatedAt(LocalDateTime.now());
        Conversation savedConversation = conversationRepository.save(conversation);

        LocalDateTime now = LocalDateTime.now();
        ConversationParticipant p1 = new ConversationParticipant(null, savedConversation, currentUser, now, now);
        ConversationParticipant p2 = new ConversationParticipant(null, savedConversation, recipient, now, now);
        participantRepository.save(p1);
        participantRepository.save(p2);

        return mapToConversationResponse(savedConversation);
    }

    public ConversationResponse getOrCreateGroupConversation(Long groupId, String currentUserEmail) {
        User currentUser = getUserByEmail(currentUserEmail);
        HostelGroup group = groupRepository.findById(groupId)
                .orElseThrow(() -> new GroupNotFoundException("Hostel group not found with ID: " + groupId));

        // Membership check: only group members or ADMIN can access
        if (currentUser.getRole() != Role.ADMIN && !membershipRepository.existsByUserIdAndGroupId(currentUser.getId(), groupId)) {
            throw new UnauthorizedConversationAccessException("You must be a member of the group to access its conversation");
        }

        Conversation conversation = conversationRepository.findByTypeAndHostelGroupId(ConversationType.GROUP, groupId)
                .orElseGet(() -> {
                    Conversation newConv = new Conversation();
                    newConv.setType(ConversationType.GROUP);
                    newConv.setHostelGroup(group);
                    newConv.setTitle(group.getName());
                    newConv.setCreatedAt(LocalDateTime.now());
                    newConv.setUpdatedAt(LocalDateTime.now());
                    return conversationRepository.save(newConv);
                });

        // Ensure user is recorded as a participant in this conversation
        if (!participantRepository.existsByConversationIdAndUserId(conversation.getId(), currentUser.getId())) {
            LocalDateTime now = LocalDateTime.now();
            ConversationParticipant participant = new ConversationParticipant(null, conversation, currentUser, now, now);
            participantRepository.save(participant);
        }

        return mapToConversationResponse(conversation);
    }

    @Transactional(readOnly = true)
    public List<ConversationSummaryResponse> getUserConversations(String currentUserEmail) {
        User currentUser = getUserByEmail(currentUserEmail);
        List<ConversationParticipant> userParticipants = participantRepository.findByUserId(currentUser.getId());

        List<ConversationSummaryResponse> summaries = new ArrayList<>();

        for (ConversationParticipant cp : userParticipants) {
            Conversation conv = cp.getConversation();

            // For GROUP conversations, verify user is still an active member of the hostel group (unless ADMIN)
            if (conv.getType() == ConversationType.GROUP && currentUser.getRole() != Role.ADMIN) {
                if (conv.getHostelGroup() == null ||
                        !membershipRepository.existsByUserIdAndGroupId(currentUser.getId(), conv.getHostelGroup().getId())) {
                    continue;
                }
            }

            // Find last message
            Optional<Message> lastMessageOpt = messageRepository.findTopByConversationIdOrderByCreatedAtDesc(conv.getId());
            String lastMessageContent = lastMessageOpt.map(Message::getContent).orElse(null);
            LocalDateTime lastMessageTime = lastMessageOpt.map(Message::getCreatedAt).orElse(null);

            // Compute unread count for current user
            LocalDateTime lastRead = cp.getLastReadAt() != null ? cp.getLastReadAt() : cp.getJoinedAt();
            long unreadCount = messageRepository.countByConversationIdAndCreatedAtAfterAndSenderIdNot(
                    conv.getId(), lastRead, currentUser.getId()
            );

            // Display title
            String displayTitle;
            Long groupId = null;
            if (conv.getType() == ConversationType.GROUP) {
                displayTitle = conv.getHostelGroup() != null ? conv.getHostelGroup().getName() : (conv.getTitle() != null ? conv.getTitle() : "Group Chat");
                groupId = conv.getHostelGroup() != null ? conv.getHostelGroup().getId() : null;
            } else {
                // For private chat: title is the other participant's name
                List<ConversationParticipant> allParticipants = participantRepository.findByConversationId(conv.getId());
                displayTitle = allParticipants.stream()
                        .filter(p -> !p.getUser().getId().equals(currentUser.getId()))
                        .findFirst()
                        .map(p -> p.getUser().getName())
                        .orElse("Private Chat");
            }

            summaries.add(new ConversationSummaryResponse(
                    conv.getId(),
                    conv.getType(),
                    groupId,
                    displayTitle,
                    lastMessageContent,
                    lastMessageTime,
                    unreadCount,
                    conv.getUpdatedAt()
            ));
        }

        // Sort by updatedAt descending
        summaries.sort(Comparator.comparing(ConversationSummaryResponse::getUpdatedAt, Comparator.nullsLast(Comparator.reverseOrder())));
        return summaries;
    }

    @Transactional(readOnly = true)
    public ConversationResponse getConversationById(Long conversationId, String currentUserEmail) {
        User currentUser = getUserByEmail(currentUserEmail);
        Conversation conversation = conversationRepository.findById(conversationId)
                .orElseThrow(() -> new ConversationNotFoundException("Conversation not found with ID: " + conversationId));

        validateAccess(conversation, currentUser);

        return mapToConversationResponse(conversation);
    }

    public void validateAccess(Conversation conversation, User user) {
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

    public User getUserByEmail(String email) {
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new UserNotFoundException("User not found with email: " + email));
    }

    public ConversationResponse mapToConversationResponse(Conversation conv) {
        List<ConversationParticipantResponse> participantResponses = participantRepository.findByConversationId(conv.getId()).stream()
                .map(p -> new ConversationParticipantResponse(
                        p.getUser().getId(),
                        p.getUser().getName(),
                        p.getUser().getEmail(),
                        p.getUser().getRole(),
                        p.getJoinedAt(),
                        p.getLastReadAt()
                ))
                .collect(Collectors.toList());

        Long groupId = conv.getHostelGroup() != null ? conv.getHostelGroup().getId() : null;
        String groupName = conv.getHostelGroup() != null ? conv.getHostelGroup().getName() : null;

        return new ConversationResponse(
                conv.getId(),
                conv.getType(),
                groupId,
                groupName,
                conv.getTitle(),
                participantResponses,
                conv.getCreatedAt(),
                conv.getUpdatedAt()
        );
    }
}
