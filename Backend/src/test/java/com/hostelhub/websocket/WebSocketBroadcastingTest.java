package com.hostelhub.websocket;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.hostelhub.controller.AnnouncementController;
import com.hostelhub.controller.ConversationController;
import com.hostelhub.dto.*;
import com.hostelhub.event.AnnouncementCreatedEvent;
import com.hostelhub.event.ConversationReadEvent;
import com.hostelhub.event.MessageCreatedEvent;
import com.hostelhub.exception.ConversationNotFoundException;
import com.hostelhub.exception.UnauthorizedConversationAccessException;
import com.hostelhub.model.AnnouncementPriority;
import com.hostelhub.model.Role;
import com.hostelhub.model.User;
import com.hostelhub.repository.*;
import com.hostelhub.service.AuthService;
import com.hostelhub.service.ConversationService;
import com.hostelhub.service.GroupMembershipService;
import com.hostelhub.service.HostelGroupService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.messaging.Message;
import org.springframework.messaging.SubscribableChannel;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.DefaultTransactionDefinition;

import java.nio.charset.StandardCharsets;
import java.security.Principal;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class WebSocketBroadcastingTest {

    @Autowired
    @Qualifier("brokerChannel")
    private SubscribableChannel brokerChannel;

    @Autowired
    private ConversationController conversationController;

    @Autowired
    private AnnouncementController announcementController;

    @Autowired
    private ChatWebSocketController chatWebSocketController;

    @Autowired
    private ApplicationEventPublisher eventPublisher;

    @Autowired
    private PlatformTransactionManager transactionManager;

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
    private User warden;
    private User admin;
    private GroupResponse group;

    private final List<Message<?>> capturedMessages = new CopyOnWriteArrayList<>();
    private final List<String> capturedDestinations = new CopyOnWriteArrayList<>();
    private boolean subscriberRegistered = false;

    private final ObjectMapper objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());

    @BeforeEach
    void setUp() {
        capturedMessages.clear();
        capturedDestinations.clear();

        if (!subscriberRegistered) {
            brokerChannel.subscribe(message -> {
                StompHeaderAccessor accessor = StompHeaderAccessor.wrap(message);
                if (accessor.getDestination() != null) {
                    capturedDestinations.add(accessor.getDestination());
                    capturedMessages.add(message);
                }
            });
            subscriberRegistered = true;
        }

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
        UserResponse wResp = authService.register(new RegisterRequest("Warden One", "warden@example.com", "Password123"));
        UserResponse aResp = authService.register(new RegisterRequest("Admin One", "admin@example.com", "Password123"));

        student1 = userRepository.findByEmail(s1Resp.getEmail()).orElseThrow();
        student2 = userRepository.findByEmail(s2Resp.getEmail()).orElseThrow();
        student3 = userRepository.findByEmail(s3Resp.getEmail()).orElseThrow();

        warden = userRepository.findByEmail(wResp.getEmail()).orElseThrow();
        warden.setRole(Role.WARDEN);
        warden = userRepository.save(warden);

        admin = userRepository.findByEmail(aResp.getEmail()).orElseThrow();
        admin.setRole(Role.ADMIN);
        admin = userRepository.save(admin);

        group = groupService.createGroup(new CreateGroupRequest("Block A", "Hostel Block A", "BLK-A"));

        capturedMessages.clear();
        capturedDestinations.clear();
    }

    private Authentication createAuth(User user) {
        UserDetails userDetails = new org.springframework.security.core.userdetails.User(
                user.getEmail(),
                "password",
                List.of(new SimpleGrantedAuthority("ROLE_" + user.getRole().name()))
        );
        return new UsernamePasswordAuthenticationToken(userDetails, null, userDetails.getAuthorities());
    }

    private Principal createPrincipal(User user) {
        return createAuth(user);
    }

    private <T> T parsePayload(Message<?> message, Class<T> targetClass) throws Exception {
        Object payload = message.getPayload();
        if (payload instanceof byte[]) {
            return objectMapper.readValue((byte[]) payload, targetClass);
        } else if (payload instanceof String) {
            return objectMapper.readValue((String) payload, targetClass);
        } else if (targetClass.isInstance(payload)) {
            return targetClass.cast(payload);
        }
        throw new IllegalArgumentException("Unknown payload type: " + payload.getClass());
    }

    // ==========================================
    // 1. MESSAGE BROADCASTING TESTS
    // ==========================================

    @Test
    @DisplayName("1. REST message creation triggers exactly one broadcast to /topic/conversations/{id}")
    void testRestMessageCreation_TriggersExactlyOneBroadcast() throws Exception {
        ConversationResponse conv = conversationService.createOrGetPrivateConversation(student2.getId(), student1.getEmail());
        capturedMessages.clear();
        capturedDestinations.clear();

        SendMessageRequest request = new SendMessageRequest("Message via REST");
        conversationController.sendMessage(conv.getId(), request, createAuth(student1));

        String expectedDestination = "/topic/conversations/" + conv.getId();
        long broadcastCount = capturedDestinations.stream().filter(d -> d.equals(expectedDestination)).count();
        assertEquals(1, broadcastCount, "REST message send should produce exactly one broadcast");

        WebSocketMessagePayload response = parsePayload(capturedMessages.get(0), WebSocketMessagePayload.class);
        assertEquals("Message via REST", response.getContent());
    }

    @Test
    @DisplayName("2. WebSocket message creation triggers exactly one broadcast to /topic/conversations/{id}")
    void testWebSocketMessageCreation_TriggersExactlyOneBroadcast() throws Exception {
        ConversationResponse conv = conversationService.createOrGetPrivateConversation(student2.getId(), student1.getEmail());
        capturedMessages.clear();
        capturedDestinations.clear();

        SendMessageRequest request = new SendMessageRequest("Message via WebSocket");
        chatWebSocketController.sendMessage(conv.getId(), request, createPrincipal(student1));

        String expectedDestination = "/topic/conversations/" + conv.getId();
        long broadcastCount = capturedDestinations.stream().filter(d -> d.equals(expectedDestination)).count();
        assertEquals(1, broadcastCount, "WebSocket message send should produce exactly one broadcast");

        WebSocketMessagePayload response = parsePayload(capturedMessages.get(0), WebSocketMessagePayload.class);
        assertEquals("Message via WebSocket", response.getContent());
    }

    @Test
    @DisplayName("3. Message is persisted before broadcast")
    void testMessagePersisted_BeforeBroadcast() throws Exception {
        ConversationResponse conv = conversationService.createOrGetPrivateConversation(student2.getId(), student1.getEmail());
        capturedMessages.clear();
        capturedDestinations.clear();

        SendMessageRequest request = new SendMessageRequest("Persistence check message");
        conversationController.sendMessage(conv.getId(), request, createAuth(student1));

        // Verify message is persisted in repository
        List<com.hostelhub.model.Message> saved = messageRepository.findByConversationIdOrderByCreatedAtAsc(conv.getId());
        assertEquals(1, saved.size());
        assertEquals("Persistence check message", saved.get(0).getContent());

        // Verify broadcast payload matches persisted record
        assertEquals(1, capturedMessages.size());
        WebSocketMessagePayload broadcastPayload = parsePayload(capturedMessages.get(0), WebSocketMessagePayload.class);
        assertEquals(saved.get(0).getId(), broadcastPayload.getId());
        assertEquals(saved.get(0).getContent(), broadcastPayload.getContent());
    }

    @Test
    @DisplayName("4. Failed persistence triggers no broadcast")
    void testFailedPersistence_TriggersNoBroadcast() {
        capturedMessages.clear();
        capturedDestinations.clear();

        SendMessageRequest request = new SendMessageRequest("Non-existent conversation");
        assertThrows(ConversationNotFoundException.class, () ->
                conversationController.sendMessage(99999L, request, createAuth(student1)));

        assertEquals(0, capturedMessages.size(), "Failed persistence must trigger no broadcast");
    }

    @Test
    @DisplayName("5. Unauthorized message creation triggers no broadcast")
    void testUnauthorizedMessageCreation_TriggersNoBroadcast() {
        ConversationResponse conv = conversationService.createOrGetPrivateConversation(student2.getId(), student1.getEmail());
        capturedMessages.clear();
        capturedDestinations.clear();

        // Student 3 is not a participant
        SendMessageRequest request = new SendMessageRequest("Intruder message");
        assertThrows(UnauthorizedConversationAccessException.class, () ->
                conversationController.sendMessage(conv.getId(), request, createAuth(student3)));

        assertEquals(0, capturedMessages.size(), "Unauthorized access must trigger no broadcast");
    }

    @Test
    @DisplayName("6. Both send paths use the same destination and compatible payload format")
    void testBothSendPaths_UseSameDestinationAndPayloadFormat() throws Exception {
        ConversationResponse conv = conversationService.createOrGetPrivateConversation(student2.getId(), student1.getEmail());
        capturedMessages.clear();
        capturedDestinations.clear();

        // 1. REST send
        MessageResponse restResponse = conversationController.sendMessage(conv.getId(), new SendMessageRequest("REST msg"), createAuth(student1)).getBody();
        assertEquals(1, capturedMessages.size());
        String restDest = capturedDestinations.get(0);
        WebSocketMessagePayload restPayload = parsePayload(capturedMessages.get(0), WebSocketMessagePayload.class);

        // Verify REST response still retains senderEmail
        assertNotNull(restResponse);
        assertEquals(student1.getEmail(), restResponse.getSenderEmail());

        capturedMessages.clear();
        capturedDestinations.clear();

        // 2. WebSocket send
        chatWebSocketController.sendMessage(conv.getId(), new SendMessageRequest("WS msg"), createPrincipal(student1));
        assertEquals(1, capturedMessages.size());
        String wsDest = capturedDestinations.get(0);
        WebSocketMessagePayload wsPayload = parsePayload(capturedMessages.get(0), WebSocketMessagePayload.class);

        // 3. Compare destinations and payload classes
        assertEquals("/topic/conversations/" + conv.getId(), restDest);
        assertEquals("/topic/conversations/" + conv.getId(), wsDest);
        assertEquals("REST msg", restPayload.getContent());
        assertEquals("WS msg", wsPayload.getContent());
        assertEquals(student1.getName(), restPayload.getSenderName());
        assertEquals(student1.getName(), wsPayload.getSenderName());
        assertEquals(student1.getId(), restPayload.getSenderId());
        assertEquals(student1.getId(), wsPayload.getSenderId());
    }

    @Test
    @DisplayName("6b. WebSocket message payload protects privacy: does not expose senderEmail or senderUsername")
    void testWebSocketMessagePayloadProtectsPrivacy() {
        ConversationResponse conv = conversationService.createOrGetPrivateConversation(student2.getId(), student1.getEmail());
        capturedMessages.clear();
        capturedDestinations.clear();

        MessageResponse restResponse = conversationController.sendMessage(conv.getId(), new SendMessageRequest("Privacy msg"), createAuth(student1)).getBody();

        // REST response retains senderEmail
        assertNotNull(restResponse);
        assertEquals(student1.getEmail(), restResponse.getSenderEmail(), "REST response must retain senderEmail for contract compatibility");

        // Broadcast happens exactly once
        assertEquals(1, capturedMessages.size(), "Message send must trigger exactly one broadcast");

        byte[] payloadBytes = (byte[]) capturedMessages.get(0).getPayload();
        String json = new String(payloadBytes, StandardCharsets.UTF_8);

        // Required message fields present in JSON
        assertTrue(json.contains("\"id\""), "JSON must contain id");
        assertTrue(json.contains("\"conversationId\""), "JSON must contain conversationId");
        assertTrue(json.contains("\"senderId\""), "JSON must contain senderId");
        assertTrue(json.contains("\"senderName\""), "JSON must contain senderName");
        assertTrue(json.contains("\"content\""), "JSON must contain content");
        assertTrue(json.contains("\"createdAt\""), "JSON must contain createdAt");
        assertTrue(json.contains("\"read\"") || json.contains("\"isRead\""), "JSON must contain read status");

        // Privacy protections: no email, username, or credential exposure
        assertFalse(json.contains("senderEmail"), "Payload must not contain senderEmail field");
        assertFalse(json.contains("senderUsername"), "Payload must not contain senderUsername field");
        assertFalse(json.contains(student1.getEmail()), "Payload must not contain user email address literal");
        assertFalse(json.contains("password"), "Payload must not contain password");
        assertFalse(json.contains("token"), "Payload must not contain token");

        // Class reflection: no sensitive fields
        java.lang.reflect.Field[] fields = WebSocketMessagePayload.class.getDeclaredFields();
        for (java.lang.reflect.Field field : fields) {
            String fieldName = field.getName().toLowerCase();
            assertFalse(fieldName.contains("email"), "WebSocketMessagePayload field must not contain email: " + field.getName());
            assertFalse(fieldName.contains("username"), "WebSocketMessagePayload field must not contain username: " + field.getName());
            assertFalse(fieldName.contains("password"), "WebSocketMessagePayload field must not contain password: " + field.getName());
        }
    }

    // ==========================================
    // 2. READ RECEIPT BROADCASTING TESTS
    // ==========================================

    @Test
    @DisplayName("7. REST read operation triggers one read-receipt broadcast")
    void testRestReadOperation_TriggersOneBroadcast() throws Exception {
        ConversationResponse conv = conversationService.createOrGetPrivateConversation(student2.getId(), student1.getEmail());
        conversationController.sendMessage(conv.getId(), new SendMessageRequest("Ping"), createAuth(student1));
        capturedMessages.clear();
        capturedDestinations.clear();

        // Student 2 marks conversation read via REST
        conversationController.markConversationAsRead(conv.getId(), createAuth(student2));

        String expectedDestination = "/topic/conversations/" + conv.getId() + "/read";
        long count = capturedDestinations.stream().filter(d -> d.equals(expectedDestination)).count();
        assertEquals(1, count, "REST markAsRead should trigger exactly one read broadcast");

        ReadReceiptEvent event = parsePayload(capturedMessages.get(0), ReadReceiptEvent.class);
        assertEquals(conv.getId(), event.getConversationId());
        assertEquals(student2.getId(), event.getReaderId());
        assertEquals(student2.getName(), event.getReaderName());
        assertNotNull(event.getReadAt());
    }

    @Test
    @DisplayName("8. WebSocket read operation triggers one read-receipt broadcast")
    void testWebSocketReadOperation_TriggersOneBroadcast() throws Exception {
        ConversationResponse conv = conversationService.createOrGetPrivateConversation(student2.getId(), student1.getEmail());
        chatWebSocketController.sendMessage(conv.getId(), new SendMessageRequest("Ping"), createPrincipal(student1));
        capturedMessages.clear();
        capturedDestinations.clear();

        // Student 2 marks read via WebSocket handler
        chatWebSocketController.markAsRead(conv.getId(), createPrincipal(student2));

        String expectedDestination = "/topic/conversations/" + conv.getId() + "/read";
        long count = capturedDestinations.stream().filter(d -> d.equals(expectedDestination)).count();
        assertEquals(1, count, "WebSocket markAsRead should trigger exactly one read broadcast");

        ReadReceiptEvent event = parsePayload(capturedMessages.get(0), ReadReceiptEvent.class);
        assertEquals(conv.getId(), event.getConversationId());
        assertEquals(student2.getId(), event.getReaderId());
        assertEquals(student2.getName(), event.getReaderName());
        assertNotNull(event.getReadAt());
    }

    @Test
    @DisplayName("9. Unauthorized read operation triggers no broadcast")
    void testUnauthorizedReadOperation_TriggersNoBroadcast() {
        ConversationResponse conv = conversationService.createOrGetPrivateConversation(student2.getId(), student1.getEmail());
        capturedMessages.clear();
        capturedDestinations.clear();

        // Student 3 is not a participant
        assertThrows(UnauthorizedConversationAccessException.class, () ->
                conversationController.markConversationAsRead(conv.getId(), createAuth(student3)));

        assertEquals(0, capturedMessages.size(), "Unauthorized read operation must trigger no broadcast");
    }

    @Test
    @DisplayName("10. Only the authenticated reader's identity is used in read receipt")
    void testOnlyAuthenticatedReaderIdentityUsed() throws Exception {
        ConversationResponse conv = conversationService.createOrGetPrivateConversation(student2.getId(), student1.getEmail());
        capturedMessages.clear();
        capturedDestinations.clear();

        conversationController.markConversationAsRead(conv.getId(), createAuth(student1));

        assertEquals(1, capturedMessages.size());
        ReadReceiptEvent event = parsePayload(capturedMessages.get(0), ReadReceiptEvent.class);
        assertEquals(student1.getId(), event.getReaderId());
        assertEquals(student1.getName(), event.getReaderName());
        assertNotNull(event.getReadAt());
    }

    @Test
    @DisplayName("10b. Read receipt payload protects privacy: does not expose email, username, or credentials")
    void testReadReceiptPayloadProtectsPrivacy() {
        ConversationResponse conv = conversationService.createOrGetPrivateConversation(student2.getId(), student1.getEmail());
        capturedMessages.clear();
        capturedDestinations.clear();

        conversationController.markConversationAsRead(conv.getId(), createAuth(student1));

        assertEquals(1, capturedMessages.size());
        byte[] payloadBytes = (byte[]) capturedMessages.get(0).getPayload();
        String json = new String(payloadBytes, StandardCharsets.UTF_8);

        // Verify JSON does not expose email, username, or credential fields
        assertFalse(json.contains("readerEmail"), "Payload must not contain readerEmail field");
        assertFalse(json.contains("readerUsername"), "Payload must not contain readerUsername field");
        assertFalse(json.contains(student1.getEmail()), "Payload must not contain user email address");
        assertFalse(json.contains("password"), "Payload must not contain password");
        assertFalse(json.contains("token"), "Payload must not contain token");

        // Verify ReadReceiptEvent contains only privacy-safe fields
        java.lang.reflect.Field[] fields = ReadReceiptEvent.class.getDeclaredFields();
        for (java.lang.reflect.Field field : fields) {
            String fieldName = field.getName().toLowerCase();
            assertFalse(fieldName.contains("email"), "ReadReceiptEvent field must not contain email: " + field.getName());
            assertFalse(fieldName.contains("username"), "ReadReceiptEvent field must not contain username: " + field.getName());
            assertFalse(fieldName.contains("password"), "ReadReceiptEvent field must not contain password: " + field.getName());
        }
    }

    // ==========================================
    // 3. ANNOUNCEMENT BROADCASTING TESTS
    // ==========================================

    @Test
    @DisplayName("11. Successful REST announcement creation triggers one group announcement broadcast")
    void testSuccessfulAnnouncementCreation_TriggersOneBroadcast() throws Exception {
        membershipService.addUserToGroup(group.getId(), warden.getId());
        capturedMessages.clear();
        capturedDestinations.clear();

        CreateAnnouncementRequest request = new CreateAnnouncementRequest("Inspection", "Details", AnnouncementPriority.NORMAL);
        announcementController.createAnnouncement(group.getId(), request, createAuth(warden));

        String expectedDestination = "/topic/groups/" + group.getId() + "/announcements";
        long count = capturedDestinations.stream().filter(d -> d.equals(expectedDestination)).count();
        assertEquals(1, count, "Announcement creation should trigger exactly one broadcast to group topic");

        AnnouncementResponse response = parsePayload(capturedMessages.get(0), AnnouncementResponse.class);
        assertEquals("Inspection", response.getTitle());
        assertEquals(group.getId(), response.getGroupId());
    }

    @Test
    @DisplayName("12. Student announcement publication is rejected and triggers no broadcast")
    void testStudentAnnouncementPublication_RejectedAndNoBroadcast() {
        membershipService.addUserToGroup(group.getId(), student1.getId());
        capturedMessages.clear();
        capturedDestinations.clear();

        CreateAnnouncementRequest request = new CreateAnnouncementRequest("Unauthorized", "Content", AnnouncementPriority.NORMAL);
        assertThrows(AccessDeniedException.class, () ->
                announcementController.createAnnouncement(group.getId(), request, createAuth(student1)));

        assertEquals(0, capturedMessages.size(), "Rejected student announcement must produce no broadcast");
    }

    @Test
    @DisplayName("13. Unauthorized warden publication is rejected and triggers no broadcast")
    void testUnauthorizedWardenPublication_RejectedAndNoBroadcast() {
        // Warden is NOT assigned to group
        capturedMessages.clear();
        capturedDestinations.clear();

        CreateAnnouncementRequest request = new CreateAnnouncementRequest("Warden Outside", "Content", AnnouncementPriority.NORMAL);
        assertThrows(AccessDeniedException.class, () ->
                announcementController.createAnnouncement(group.getId(), request, createAuth(warden)));

        assertEquals(0, capturedMessages.size(), "Unassigned warden announcement must produce no broadcast");
    }

    @Test
    @DisplayName("14. Authorized warden/admin publication follows existing policy")
    void testAuthorizedAdminPublication_FollowsPolicyAndBroadcasts() {
        capturedMessages.clear();
        capturedDestinations.clear();

        CreateAnnouncementRequest request = new CreateAnnouncementRequest("Admin Notice", "All hostels notice", AnnouncementPriority.HIGH);
        announcementController.createAnnouncement(group.getId(), request, createAuth(admin));

        String expectedDestination = "/topic/groups/" + group.getId() + "/announcements";
        long count = capturedDestinations.stream().filter(d -> d.equals(expectedDestination)).count();
        assertEquals(1, count, "Admin announcement publication should trigger broadcast");
    }

    @Test
    @DisplayName("15. Failed announcement persistence triggers no broadcast")
    void testFailedAnnouncementPersistence_TriggersNoBroadcast() {
        capturedMessages.clear();
        capturedDestinations.clear();

        CreateAnnouncementRequest request = new CreateAnnouncementRequest("Non-existent Group", "Content", AnnouncementPriority.NORMAL);
        assertThrows(com.hostelhub.exception.GroupNotFoundException.class, () ->
                announcementController.createAnnouncement(99999L, request, createAuth(admin)));

        assertEquals(0, capturedMessages.size(), "Failed announcement creation must produce no broadcast");
    }

    @Test
    @DisplayName("16. Transaction rollback triggers no broadcast")
    void testTransactionRollback_TriggersNoBroadcast() {
        ConversationResponse conv = conversationService.createOrGetPrivateConversation(student2.getId(), student1.getEmail());
        capturedMessages.clear();
        capturedDestinations.clear();

        // Run in an explicit programmatic transaction that is rolled back
        TransactionStatus status = transactionManager.getTransaction(new DefaultTransactionDefinition());
        try {
            MessageCreatedEvent event = new MessageCreatedEvent(
                    conv.getId(),
                    new WebSocketMessagePayload(999L, conv.getId(), student1.getId(), student1.getName(), "Rolled back", null, true)
            );
            eventPublisher.publishEvent(event);
        } finally {
            transactionManager.rollback(status);
        }

        // AFTER_COMMIT listeners do NOT fire on rolled back transactions
        assertEquals(0, capturedMessages.size(), "Rolled back transaction must trigger no broadcast");
    }

    @Test
    @DisplayName("17. Event published without active transaction triggers zero broadcasts")
    void testEventPublishedWithoutActiveTransaction_TriggersZeroBroadcasts() {
        capturedMessages.clear();
        capturedDestinations.clear();

        // Ensure no transaction synchronization is active
        assertFalse(org.springframework.transaction.support.TransactionSynchronizationManager.isSynchronizationActive(),
                "Transaction synchronization must be inactive for this test");

        // Publish event directly without any active transaction
        MessageCreatedEvent event = new MessageCreatedEvent(
                100L,
                new WebSocketMessagePayload(100L, 100L, student1.getId(), student1.getName(), "No tx message", null, true)
        );
        eventPublisher.publishEvent(event);

        assertEquals(0, capturedMessages.size(),
                "Event published without an active transaction must produce zero broadcasts when fallbackExecution=false");
    }

    @Test
    @DisplayName("18. Event published with committed transaction triggers exactly one broadcast")
    void testEventPublishedWithCommittedTransaction_TriggersExactlyOneBroadcast() {
        ConversationResponse conv = conversationService.createOrGetPrivateConversation(student2.getId(), student1.getEmail());
        capturedMessages.clear();
        capturedDestinations.clear();

        // Explicit programmatic transaction committed
        TransactionStatus status = transactionManager.getTransaction(new DefaultTransactionDefinition());
        try {
            MessageCreatedEvent event = new MessageCreatedEvent(
                    conv.getId(),
                    new WebSocketMessagePayload(998L, conv.getId(), student1.getId(), student1.getName(), "Committed tx", null, true)
            );
            eventPublisher.publishEvent(event);
        } finally {
            transactionManager.commit(status);
        }

        assertEquals(1, capturedMessages.size(),
                "Committed transaction must trigger exactly one broadcast");
    }
}
