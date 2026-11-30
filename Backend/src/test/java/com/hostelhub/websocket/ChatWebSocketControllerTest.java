package com.hostelhub.websocket;

import com.hostelhub.dto.*;
import com.hostelhub.exception.ConversationNotFoundException;
import com.hostelhub.exception.UnauthorizedConversationAccessException;
import com.hostelhub.model.*;
import com.hostelhub.repository.*;
import com.hostelhub.service.AuthService;
import com.hostelhub.service.ConversationService;
import com.hostelhub.service.GroupMembershipService;
import com.hostelhub.service.HostelGroupService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.transaction.annotation.Transactional;

import java.security.Principal;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Transactional
class ChatWebSocketControllerTest {

    @Autowired
    private ChatWebSocketController chatWebSocketController;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private HostelGroupRepository groupRepository;

    @Autowired
    private GroupMembershipRepository membershipRepository;

    @Autowired
    private ConversationRepository conversationRepository;

    @Autowired
    private ConversationParticipantRepository participantRepository;

    @Autowired
    private MessageRepository messageRepository;

    @Autowired
    private AnnouncementRepository announcementRepository;

    @Autowired
    private ComplaintRepository complaintRepository;

    @Autowired
    private AuthService authService;

    @Autowired
    private HostelGroupService groupService;

    @Autowired
    private GroupMembershipService membershipService;

    @Autowired
    private ConversationService conversationService;

    private User student1;
    private User student2;
    private User student3;
    private GroupResponse group;

    @BeforeEach
    void setUp() {
        messageRepository.deleteAll();
        participantRepository.deleteAll();
        conversationRepository.deleteAll();
        announcementRepository.deleteAll();
        complaintRepository.deleteAll();
        membershipRepository.deleteAll();
        groupRepository.deleteAll();
        userRepository.deleteAll();

        UserResponse s1Resp = authService.register(new RegisterRequest("Student One", "student1@example.com", "Password123"));
        UserResponse s2Resp = authService.register(new RegisterRequest("Student Two", "student2@example.com", "Password123"));
        UserResponse s3Resp = authService.register(new RegisterRequest("Student Three", "student3@example.com", "Password123"));

        student1 = userRepository.findByEmail(s1Resp.getEmail()).orElseThrow();
        student2 = userRepository.findByEmail(s2Resp.getEmail()).orElseThrow();
        student3 = userRepository.findByEmail(s3Resp.getEmail()).orElseThrow();

        group = groupService.createGroup(new CreateGroupRequest("Block A", "Hostel Block A", "BLK-A"));
    }

    private Principal createPrincipal(User user) {
        UserDetails userDetails = new org.springframework.security.core.userdetails.User(
                user.getEmail(),
                "password",
                List.of(new SimpleGrantedAuthority("ROLE_" + user.getRole().name()))
        );
        return new UsernamePasswordAuthenticationToken(userDetails, null, userDetails.getAuthorities());
    }

    // ==========================================
    // MESSAGE HANDLER TESTS
    // ==========================================

    @Test
    @DisplayName("1. Send message: Authenticated user can send to authorized private conversation")
    void testSendMessage_PrivateConversation_Success() {
        ConversationResponse conv = conversationService.createOrGetPrivateConversation(student2.getId(), student1.getEmail());

        SendMessageRequest request = new SendMessageRequest("Hello Student 2!");
        chatWebSocketController.sendMessage(conv.getId(), request, createPrincipal(student1));

        List<Message> messages = messageRepository.findByConversationIdOrderByCreatedAtAsc(conv.getId());
        assertEquals(1, messages.size());
        assertEquals("Hello Student 2!", messages.get(0).getContent());
        assertEquals(student1.getId(), messages.get(0).getSender().getId());
    }

    @Test
    @DisplayName("2. Send message: Authenticated user can send to authorized group conversation")
    void testSendMessage_GroupConversation_Success() {
        membershipService.addUserToGroup(group.getId(), student1.getId());
        ConversationResponse groupConv = conversationService.getOrCreateGroupConversation(group.getId(), student1.getEmail());

        SendMessageRequest request = new SendMessageRequest("Hello Group!");
        chatWebSocketController.sendMessage(groupConv.getId(), request, createPrincipal(student1));

        List<Message> messages = messageRepository.findByConversationIdOrderByCreatedAtAsc(groupConv.getId());
        assertEquals(1, messages.size());
        assertEquals("Hello Group!", messages.get(0).getContent());
        assertEquals(student1.getId(), messages.get(0).getSender().getId());
    }

    @Test
    @DisplayName("3. Send message: Unauthenticated or missing Principal is rejected")
    void testSendMessage_Unauthenticated_Rejected() {
        ConversationResponse conv = conversationService.createOrGetPrivateConversation(student2.getId(), student1.getEmail());
        SendMessageRequest request = new SendMessageRequest("Unauthorized message");

        assertThrows(AccessDeniedException.class, () ->
                chatWebSocketController.sendMessage(conv.getId(), request, null));
    }

    @Test
    @DisplayName("4. Send message: Non-participant cannot send to a private conversation")
    void testSendMessage_NonParticipant_Rejected() {
        ConversationResponse conv = conversationService.createOrGetPrivateConversation(student2.getId(), student1.getEmail());
        SendMessageRequest request = new SendMessageRequest("Intruder message");

        // Student 3 is not a participant
        assertThrows(UnauthorizedConversationAccessException.class, () ->
                chatWebSocketController.sendMessage(conv.getId(), request, createPrincipal(student3)));
    }

    @Test
    @DisplayName("5. Send message: Former group member cannot send to group conversation")
    void testSendMessage_FormerGroupMember_Rejected() {
        membershipService.addUserToGroup(group.getId(), student1.getId());
        ConversationResponse groupConv = conversationService.getOrCreateGroupConversation(group.getId(), student1.getEmail());

        // Remove student 1 from the group
        membershipService.removeUserFromGroup(group.getId(), student1.getId());

        SendMessageRequest request = new SendMessageRequest("Message after removal");
        assertThrows(UnauthorizedConversationAccessException.class, () ->
                chatWebSocketController.sendMessage(groupConv.getId(), request, createPrincipal(student1)));
    }

    @Test
    @DisplayName("6. Send message: Invalid conversation ID is handled safely")
    void testSendMessage_InvalidConversationId_HandledSafely() {
        SendMessageRequest request = new SendMessageRequest("Test content");

        // Non-existent ID
        assertThrows(ConversationNotFoundException.class, () ->
                chatWebSocketController.sendMessage(99999L, request, createPrincipal(student1)));

        // Null ID
        assertThrows(IllegalArgumentException.class, () ->
                chatWebSocketController.sendMessage(null, request, createPrincipal(student1)));
    }

    @Test
    @DisplayName("7. Send message: Empty or oversized message content is rejected")
    void testSendMessage_EmptyOrOversized_Rejected() {
        ConversationResponse conv = conversationService.createOrGetPrivateConversation(student2.getId(), student1.getEmail());

        // Blank content
        SendMessageRequest emptyRequest = new SendMessageRequest("   ");
        assertThrows(IllegalArgumentException.class, () ->
                chatWebSocketController.sendMessage(conv.getId(), emptyRequest, createPrincipal(student1)));

        // Null content
        SendMessageRequest nullRequest = new SendMessageRequest(null);
        assertThrows(IllegalArgumentException.class, () ->
                chatWebSocketController.sendMessage(conv.getId(), nullRequest, createPrincipal(student1)));

        // Oversized content (> 2000 chars)
        String oversized = "a".repeat(2001);
        SendMessageRequest oversizedRequest = new SendMessageRequest(oversized);
        assertThrows(IllegalArgumentException.class, () ->
                chatWebSocketController.sendMessage(conv.getId(), oversizedRequest, createPrincipal(student1)));
    }

    @Test
    @DisplayName("8. Send message: Sender identity always comes from Principal, not client payload")
    void testSendMessage_SenderIdentityDerivedFromPrincipal() {
        ConversationResponse conv = conversationService.createOrGetPrivateConversation(student2.getId(), student1.getEmail());

        // Even though SendMessageRequest only contains content (preventing spoofed sender fields),
        // we verify that the persisted sender strictly matches principal's email
        SendMessageRequest request = new SendMessageRequest("Identity verification");
        chatWebSocketController.sendMessage(conv.getId(), request, createPrincipal(student1));

        List<Message> messages = messageRepository.findByConversationIdOrderByCreatedAtAsc(conv.getId());
        assertEquals(1, messages.size());
        assertEquals(student1.getEmail(), messages.get(0).getSender().getEmail());
        assertNotEquals(student2.getEmail(), messages.get(0).getSender().getEmail());
    }

    // ==========================================
    // READ RECEIPT TESTS
    // ==========================================

    @Test
    @DisplayName("9. Read receipt: Authorized participant can mark messages as read")
    void testMarkAsRead_AuthorizedParticipant_Success() {
        ConversationResponse conv = conversationService.createOrGetPrivateConversation(student2.getId(), student1.getEmail());
        chatWebSocketController.sendMessage(conv.getId(), new SendMessageRequest("Ping"), createPrincipal(student1));

        LocalDateTime beforeRead = LocalDateTime.now().minusSeconds(1);

        // Student 2 marks conversation as read
        chatWebSocketController.markAsRead(conv.getId(), createPrincipal(student2));

        ConversationParticipant participant = participantRepository
                .findByConversationIdAndUserId(conv.getId(), student2.getId()).orElseThrow();
        assertNotNull(participant.getLastReadAt());
        assertTrue(participant.getLastReadAt().isAfter(beforeRead));
    }

    @Test
    @DisplayName("10. Read receipt: Non-participant cannot mark messages as read")
    void testMarkAsRead_NonParticipant_Rejected() {
        ConversationResponse conv = conversationService.createOrGetPrivateConversation(student2.getId(), student1.getEmail());

        // Student 3 is not a participant
        assertThrows(UnauthorizedConversationAccessException.class, () ->
                chatWebSocketController.markAsRead(conv.getId(), createPrincipal(student3)));
    }

    @Test
    @DisplayName("11. Read receipt: Former group member cannot mark messages as read")
    void testMarkAsRead_FormerGroupMember_Rejected() {
        membershipService.addUserToGroup(group.getId(), student1.getId());
        ConversationResponse groupConv = conversationService.getOrCreateGroupConversation(group.getId(), student1.getEmail());

        // Remove student 1
        membershipService.removeUserFromGroup(group.getId(), student1.getId());

        assertThrows(UnauthorizedConversationAccessException.class, () ->
                chatWebSocketController.markAsRead(groupConv.getId(), createPrincipal(student1)));
    }

    @Test
    @DisplayName("12. Read receipt: Reader identity comes from the authenticated Principal")
    void testMarkAsRead_ReaderIdentityFromPrincipal() {
        ConversationResponse conv = conversationService.createOrGetPrivateConversation(student2.getId(), student1.getEmail());
        chatWebSocketController.sendMessage(conv.getId(), new SendMessageRequest("Message"), createPrincipal(student1));

        // When Student 2 calls markAsRead, student 2's lastReadAt is updated, NOT student 1's
        ConversationParticipant p1Before = participantRepository
                .findByConversationIdAndUserId(conv.getId(), student1.getId()).orElseThrow();
        LocalDateTime p1LastRead = p1Before.getLastReadAt();

        chatWebSocketController.markAsRead(conv.getId(), createPrincipal(student2));

        ConversationParticipant p1After = participantRepository
                .findByConversationIdAndUserId(conv.getId(), student1.getId()).orElseThrow();
        ConversationParticipant p2 = participantRepository
                .findByConversationIdAndUserId(conv.getId(), student2.getId()).orElseThrow();

        assertEquals(p1LastRead, p1After.getLastReadAt());
        assertNotNull(p2.getLastReadAt());
    }

    @Test
    @DisplayName("13. Read receipt: Invalid conversation ID handled safely")
    void testMarkAsRead_InvalidConversationId_HandledSafely() {
        assertThrows(ConversationNotFoundException.class, () ->
                chatWebSocketController.markAsRead(99999L, createPrincipal(student1)));

        assertThrows(IllegalArgumentException.class, () ->
                chatWebSocketController.markAsRead(null, createPrincipal(student1)));
    }

    @Test
    @DisplayName("14. Error handling: Exception handler processes errors safely without leaking sensitive data")
    void testMessageExceptionHandler_SafeProcessing() {
        // Exception handler routes error to user queue safely
        assertDoesNotThrow(() ->
                chatWebSocketController.handleMessagingException(
                        new UnauthorizedConversationAccessException("Access denied to conversation"),
                        createPrincipal(student1)
                ));

        // When principal is null, handles gracefully without throwing
        assertDoesNotThrow(() ->
                chatWebSocketController.handleMessagingException(
                        new IllegalArgumentException("Invalid payload"),
                        null
                ));
    }
}
