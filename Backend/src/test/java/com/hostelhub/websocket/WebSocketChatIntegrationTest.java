package com.hostelhub.websocket;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.hostelhub.controller.AnnouncementController;
import com.hostelhub.controller.ConversationController;
import com.hostelhub.dto.*;
import com.hostelhub.model.AnnouncementPriority;
import com.hostelhub.model.Role;
import com.hostelhub.repository.*;
import com.hostelhub.security.JwtUtils;
import com.hostelhub.service.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.messaging.converter.MappingJackson2MessageConverter;
import org.springframework.messaging.simp.stomp.*;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.messaging.WebSocketStompClient;

import java.lang.reflect.Type;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class WebSocketChatIntegrationTest {

    @LocalServerPort
    private int port;

    @Autowired
    private MessageRepository messageRepository;

    @Autowired
    private ConversationParticipantRepository participantRepository;

    @Autowired
    private ConversationRepository conversationRepository;

    @Autowired
    private AnnouncementRepository announcementRepository;

    @Autowired
    private ComplaintRepository complaintRepository;

    @Autowired
    private GroupMembershipRepository membershipRepository;

    @Autowired
    private HostelGroupRepository groupRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AuthService authService;

    @Autowired
    private ConversationService conversationService;

    @Autowired
    private HostelGroupService groupService;

    @Autowired
    private GroupMembershipService membershipService;

    @Autowired
    private AnnouncementService announcementService;

    @Autowired
    private AnnouncementController announcementController;

    @Autowired
    private ConversationController conversationController;

    @Autowired
    private JwtUtils jwtUtils;

    private UserResponse student1;
    private UserResponse student2;
    private UserResponse warden;
    private GroupResponse group;

    private String student1Token;
    private String student2Token;
    private String wardenToken;

    private WebSocketStompClient stompClient;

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

        student1 = authService.register(new RegisterRequest("Student Aman", "aman@example.com", "Password123"));
        student2 = authService.register(new RegisterRequest("Student Rohit", "rohit@example.com", "Password123"));
        warden = authService.registerWithRole(new RegisterRequest("Warden Sharma", "warden@example.com", "Password123"), Role.WARDEN);

        student1Token = jwtUtils.generateToken(student1.getEmail(), student1.getRole().name());
        student2Token = jwtUtils.generateToken(student2.getEmail(), student2.getRole().name());
        wardenToken = jwtUtils.generateToken(warden.getEmail(), warden.getRole().name());

        group = groupService.createGroup(new CreateGroupRequest("Block A", "Hostel Block A", "BLK-A"));
        membershipService.addUserToGroup(group.getId(), student1.getId());
        membershipService.addUserToGroup(group.getId(), student2.getId());
        membershipService.addUserToGroup(group.getId(), warden.getId());

        StandardWebSocketClient standardWebSocketClient = new StandardWebSocketClient();
        stompClient = new WebSocketStompClient(standardWebSocketClient);

        MappingJackson2MessageConverter converter = new MappingJackson2MessageConverter();
        ObjectMapper mapper = new ObjectMapper();
        mapper.registerModule(new JavaTimeModule());
        mapper.disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        converter.setObjectMapper(mapper);
        stompClient.setMessageConverter(converter);
    }

    private StompSession connectWithToken(String token) throws Exception {
        StompHeaders connectHeaders = new StompHeaders();
        connectHeaders.add("Authorization", "Bearer " + token);

        String url = "ws://localhost:" + port + "/ws";
        return stompClient.connectAsync(url, (WebSocketHttpHeaders) null, connectHeaders, new StompSessionHandlerAdapter() {}).get(5, TimeUnit.SECONDS);
    }

    @Test
    @DisplayName("Integration: Real-time private message delivery between subscribed users")
    void testRealTimeMessageDelivery_PrivateConversation() throws Exception {
        // 1. Create private conversation between student1 and student2
        ConversationResponse conv = conversationService.createOrGetPrivateConversation(student2.getId(), student1.getEmail());

        // 2. Student 2 connects and subscribes to conversation topic
        StompSession student2Session = connectWithToken(student2Token);
        CompletableFuture<WebSocketMessagePayload> messageFuture = new CompletableFuture<>();

        student2Session.subscribe("/topic/conversations/" + conv.getId(), new StompFrameHandler() {
            @Override
            public Type getPayloadType(StompHeaders headers) {
                return WebSocketMessagePayload.class;
            }

            @Override
            public void handleFrame(StompHeaders headers, Object payload) {
                messageFuture.complete((WebSocketMessagePayload) payload);
            }
        });

        // Small wait to ensure subscription is registered in broker
        Thread.sleep(300);

        // 3. Student 1 connects and sends message via /app/chat/{convId}/send
        StompSession student1Session = connectWithToken(student1Token);
        SendMessageRequest request = new SendMessageRequest("Hey Rohit, real-time WebSocket works!");
        student1Session.send("/app/chat/" + conv.getId() + "/send", request);

        // 4. Verify Student 2 receives the real-time message payload
        WebSocketMessagePayload received = messageFuture.get(5, TimeUnit.SECONDS);
        assertNotNull(received);
        assertEquals("Hey Rohit, real-time WebSocket works!", received.getContent());
        assertEquals(student1.getName(), received.getSenderName());
        assertEquals(student1.getId(), received.getSenderId());
        assertEquals(conv.getId(), received.getConversationId());

        student1Session.disconnect();
        student2Session.disconnect();
    }

    @Test
    @DisplayName("Integration: Real-time read receipt synchronization between participants")
    void testRealTimeReadReceiptSynchronization() throws Exception {
        ConversationResponse conv = conversationService.createOrGetPrivateConversation(student2.getId(), student1.getEmail());

        // Student 1 connects and listens on /topic/conversations/{convId}/read
        StompSession student1Session = connectWithToken(student1Token);
        CompletableFuture<ReadReceiptEvent> readReceiptFuture = new CompletableFuture<>();

        student1Session.subscribe("/topic/conversations/" + conv.getId() + "/read", new StompFrameHandler() {
            @Override
            public Type getPayloadType(StompHeaders headers) {
                return ReadReceiptEvent.class;
            }

            @Override
            public void handleFrame(StompHeaders headers, Object payload) {
                readReceiptFuture.complete((ReadReceiptEvent) payload);
            }
        });

        Thread.sleep(300);

        // Student 2 sends read event via /app/chat/{convId}/read
        StompSession student2Session = connectWithToken(student2Token);
        student2Session.send("/app/chat/" + conv.getId() + "/read", null);

        // Verify Student 1 receives read event
        ReadReceiptEvent event = readReceiptFuture.get(5, TimeUnit.SECONDS);
        assertNotNull(event);
        assertEquals(conv.getId(), event.getConversationId());
        assertEquals(student2.getId(), event.getReaderId());
        assertEquals(student2.getName(), event.getReaderName());

        student1Session.disconnect();
        student2Session.disconnect();
    }

    @Test
    @DisplayName("Integration: Real-time group message delivery to all active members")
    void testRealTimeMessageDelivery_GroupConversation() throws Exception {
        // 1. Get or create group conversation
        ConversationResponse groupConv = conversationService.getOrCreateGroupConversation(group.getId(), student1.getEmail());

        // 2. Student 2 connects and subscribes to group conversation topic
        StompSession student2Session = connectWithToken(student2Token);
        CompletableFuture<WebSocketMessagePayload> messageFuture = new CompletableFuture<>();

        student2Session.subscribe("/topic/conversations/" + groupConv.getId(), new StompFrameHandler() {
            @Override
            public Type getPayloadType(StompHeaders headers) {
                return WebSocketMessagePayload.class;
            }

            @Override
            public void handleFrame(StompHeaders headers, Object payload) {
                messageFuture.complete((WebSocketMessagePayload) payload);
            }
        });

        Thread.sleep(300);

        // 3. Student 1 sends message to group conversation via /app/chat/{id}/send
        StompSession student1Session = connectWithToken(student1Token);
        SendMessageRequest request = new SendMessageRequest("Hello Block A group chat!");
        student1Session.send("/app/chat/" + groupConv.getId() + "/send", request);

        // 4. Verify Student 2 receives group message
        WebSocketMessagePayload received = messageFuture.get(5, TimeUnit.SECONDS);
        assertNotNull(received);
        assertEquals("Hello Block A group chat!", received.getContent());
        assertEquals(student1.getName(), received.getSenderName());
        assertEquals(student1.getId(), received.getSenderId());
        assertEquals(groupConv.getId(), received.getConversationId());

        student1Session.disconnect();
        student2Session.disconnect();
    }

    @Test
    @DisplayName("Integration: Real-time announcement broadcast to subscribed students")
    void testRealTimeAnnouncementBroadcast() throws Exception {
        // Student 1 connects and listens to group announcements
        StompSession student1Session = connectWithToken(student1Token);
        CompletableFuture<AnnouncementResponse> announcementFuture = new CompletableFuture<>();

        student1Session.subscribe("/topic/groups/" + group.getId() + "/announcements", new StompFrameHandler() {
            @Override
            public Type getPayloadType(StompHeaders headers) {
                return AnnouncementResponse.class;
            }

            @Override
            public void handleFrame(StompHeaders headers, Object payload) {
                announcementFuture.complete((AnnouncementResponse) payload);
            }
        });

        Thread.sleep(300);

        // Warden publishes announcement via AnnouncementController
        CreateAnnouncementRequest request = new CreateAnnouncementRequest(
                "Hostel Inspection",
                "Inspection at 6 PM today",
                AnnouncementPriority.HIGH
        );

        org.springframework.security.core.Authentication auth =
                new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(
                        warden.getEmail(),
                        null,
                        java.util.List.of(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_WARDEN"))
                );

        announcementController.createAnnouncement(group.getId(), request, auth);

        AnnouncementResponse received = announcementFuture.get(5, TimeUnit.SECONDS);
        assertNotNull(received);
        assertEquals("Hostel Inspection", received.getTitle());
        assertEquals("Inspection at 6 PM today", received.getContent());
        assertEquals(group.getId(), received.getGroupId());

        student1Session.disconnect();
    }

    @Test
    @DisplayName("End-to-End: Full message lifecycle across REST and WebSocket with privacy guarantees")
    void testCompleteMessageLifecycle_RestAndWebSocket_WithPrivacyVerification() throws Exception {
        ConversationResponse conv = conversationService.createOrGetPrivateConversation(student2.getId(), student1.getEmail());

        // 1. User A (Student 2) connects with valid JWT
        StompSession student2Session = connectWithToken(student2Token);
        java.util.concurrent.BlockingQueue<WebSocketMessagePayload> receivedMessages = new java.util.concurrent.LinkedBlockingQueue<>();

        // 2. User A subscribes to authorized conversation topic
        student2Session.subscribe("/topic/conversations/" + conv.getId(), new StompFrameHandler() {
            @Override
            public Type getPayloadType(StompHeaders headers) {
                return WebSocketMessagePayload.class;
            }

            @Override
            public void handleFrame(StompHeaders headers, Object payload) {
                receivedMessages.add((WebSocketMessagePayload) payload);
            }
        });

        Thread.sleep(300);

        // 3. User B (Student 1) sends message through REST endpoint
        org.springframework.security.core.Authentication auth1 =
                new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(
                        student1.getEmail(),
                        null,
                        java.util.List.of(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_STUDENT"))
                );

        org.springframework.http.ResponseEntity<MessageResponse> restEntity =
                conversationController.sendMessage(conv.getId(), new SendMessageRequest("REST Message 1"), auth1);

        // Verify REST response retains senderEmail contract
        assertNotNull(restEntity.getBody());
        assertEquals("aman@example.com", restEntity.getBody().getSenderEmail());
        assertEquals("REST Message 1", restEntity.getBody().getContent());

        // 4. User A receives real-time broadcast of REST message
        WebSocketMessagePayload firstPayload = receivedMessages.poll(5, TimeUnit.SECONDS);
        assertNotNull(firstPayload, "User A must receive real-time broadcast of REST message");
        assertEquals("REST Message 1", firstPayload.getContent());
        assertEquals(student1.getName(), firstPayload.getSenderName());
        assertEquals(student1.getId(), firstPayload.getSenderId());
        assertEquals(conv.getId(), firstPayload.getConversationId());

        // 5. User B sends message through WebSocket endpoint
        StompSession student1Session = connectWithToken(student1Token);
        student1Session.send("/app/chat/" + conv.getId() + "/send", new SendMessageRequest("WebSocket Message 2"));

        // 6. User A receives real-time broadcast of WebSocket message
        WebSocketMessagePayload secondPayload = receivedMessages.poll(5, TimeUnit.SECONDS);
        assertNotNull(secondPayload, "User A must receive real-time broadcast of WebSocket message");
        assertEquals("WebSocket Message 2", secondPayload.getContent());
        assertEquals(student1.getName(), secondPayload.getSenderName());
        assertEquals(student1.getId(), secondPayload.getSenderId());

        // 7. Both paths persist messages correctly in database
        var savedMessages = messageRepository.findByConversationIdOrderByCreatedAtAsc(conv.getId());
        assertEquals(2, savedMessages.size(), "Both messages must be persisted in repository");
        assertEquals("REST Message 1", savedMessages.get(0).getContent());
        assertEquals("WebSocket Message 2", savedMessages.get(1).getContent());

        // 8. Verify no duplicate broadcasts occurred
        assertNull(receivedMessages.poll(500, TimeUnit.MILLISECONDS), "No duplicate broadcasts should occur");

        student1Session.disconnect();
        student2Session.disconnect();
    }

    @Test
    @DisplayName("End-to-End: Full read-receipt lifecycle across REST and WebSocket with privacy")
    void testCompleteReadReceiptLifecycle_RestAndWebSocket_WithPrivacy() throws Exception {
        ConversationResponse conv = conversationService.createOrGetPrivateConversation(student2.getId(), student1.getEmail());

        // 1. User A (Student 1) connects and subscribes to /topic/conversations/{convId}/read
        StompSession student1Session = connectWithToken(student1Token);
        java.util.concurrent.BlockingQueue<ReadReceiptEvent> receivedReceipts = new java.util.concurrent.LinkedBlockingQueue<>();

        student1Session.subscribe("/topic/conversations/" + conv.getId() + "/read", new StompFrameHandler() {
            @Override
            public Type getPayloadType(StompHeaders headers) {
                return ReadReceiptEvent.class;
            }

            @Override
            public void handleFrame(StompHeaders headers, Object payload) {
                receivedReceipts.add((ReadReceiptEvent) payload);
            }
        });

        Thread.sleep(300);

        // 2. User B (Student 2) marks read via REST
        org.springframework.security.core.Authentication auth2 =
                new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(
                        student2.getEmail(),
                        null,
                        java.util.List.of(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_STUDENT"))
                );
        conversationController.markConversationAsRead(conv.getId(), auth2);

        // 3. User A receives read receipt broadcast from REST operation
        ReadReceiptEvent restReceipt = receivedReceipts.poll(5, TimeUnit.SECONDS);
        assertNotNull(restReceipt);
        assertEquals(student2.getId(), restReceipt.getReaderId());
        assertEquals(student2.getName(), restReceipt.getReaderName());
        assertEquals(conv.getId(), restReceipt.getConversationId());
        assertNotNull(restReceipt.getReadAt());

        // 4. User B marks read via WebSocket
        StompSession student2Session = connectWithToken(student2Token);
        student2Session.send("/app/chat/" + conv.getId() + "/read", null);

        // 5. User A receives read receipt broadcast from WebSocket operation
        ReadReceiptEvent wsReceipt = receivedReceipts.poll(5, TimeUnit.SECONDS);
        assertNotNull(wsReceipt);
        assertEquals(student2.getId(), wsReceipt.getReaderId());
        assertEquals(student2.getName(), wsReceipt.getReaderName());

        // 6. Verify database participant record is updated
        var participant = participantRepository.findByConversationIdAndUserId(conv.getId(), student2.getId());
        assertTrue(participant.isPresent());
        assertNotNull(participant.get().getLastReadAt());

        // 7. Verify no duplicate broadcast
        assertNull(receivedReceipts.poll(500, TimeUnit.MILLISECONDS));

        student1Session.disconnect();
        student2Session.disconnect();
    }

    @Test
    @DisplayName("End-to-End: Announcement lifecycle and authorization verification")
    void testAnnouncementLifecycle_RestAndSecurity() throws Exception {
        // 1. Student 1 subscribes to group announcements
        StompSession student1Session = connectWithToken(student1Token);
        java.util.concurrent.BlockingQueue<AnnouncementResponse> received = new java.util.concurrent.LinkedBlockingQueue<>();

        student1Session.subscribe("/topic/groups/" + group.getId() + "/announcements", new StompFrameHandler() {
            @Override
            public Type getPayloadType(StompHeaders headers) {
                return AnnouncementResponse.class;
            }

            @Override
            public void handleFrame(StompHeaders headers, Object payload) {
                received.add((AnnouncementResponse) payload);
            }
        });

        Thread.sleep(300);

        // 2. Authorized Warden creates announcement via REST
        org.springframework.security.core.Authentication wardenAuth =
                new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(
                        warden.getEmail(),
                        null,
                        java.util.List.of(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_WARDEN"))
                );

        CreateAnnouncementRequest req = new CreateAnnouncementRequest("Maintenance Notice", "Water supply interrupted", AnnouncementPriority.NORMAL);
        announcementController.createAnnouncement(group.getId(), req, wardenAuth);

        // 3. Student 1 receives announcement broadcast
        AnnouncementResponse broadcast = received.poll(5, TimeUnit.SECONDS);
        assertNotNull(broadcast);
        assertEquals("Maintenance Notice", broadcast.getTitle());
        assertEquals("Water supply interrupted", broadcast.getContent());

        // 4. Student attempt to create announcement is rejected
        org.springframework.security.core.Authentication studentAuth =
                new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(
                        student1.getEmail(),
                        null,
                        java.util.List.of(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_STUDENT"))
                );
        assertThrows(org.springframework.security.access.AccessDeniedException.class, () ->
                announcementController.createAnnouncement(group.getId(), req, studentAuth));

        // 5. Unassigned warden attempt to create announcement is rejected
        UserResponse unassignedWarden = authService.registerWithRole(
                new RegisterRequest("Outside Warden", "outside@example.com", "Password123"),
                Role.WARDEN
        );
        org.springframework.security.core.Authentication outsideAuth =
                new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(
                        unassignedWarden.getEmail(),
                        null,
                        java.util.List.of(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_WARDEN"))
                );
        assertThrows(org.springframework.security.access.AccessDeniedException.class, () ->
                announcementController.createAnnouncement(group.getId(), req, outsideAuth));

        student1Session.disconnect();
    }
}
