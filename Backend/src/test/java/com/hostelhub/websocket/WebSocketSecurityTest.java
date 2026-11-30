package com.hostelhub.websocket;

import com.hostelhub.dto.*;
import com.hostelhub.model.Role;
import com.hostelhub.repository.*;
import com.hostelhub.security.JwtUtils;
import com.hostelhub.service.*;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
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
import org.springframework.web.socket.sockjs.client.SockJsClient;
import org.springframework.web.socket.sockjs.client.Transport;
import org.springframework.web.socket.sockjs.client.WebSocketTransport;

import javax.crypto.SecretKey;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class WebSocketSecurityTest {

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
    private JwtUtils jwtUtils;

    private UserResponse student1;
    private UserResponse student2;
    private UserResponse student3;
    private GroupResponse group;

    private String student1Token;
    private String student2Token;
    private String student3Token;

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

        student1 = authService.register(new RegisterRequest("Student One", "student1@example.com", "Password123"));
        student2 = authService.register(new RegisterRequest("Student Two", "student2@example.com", "Password123"));
        student3 = authService.register(new RegisterRequest("Student Three", "student3@example.com", "Password123"));

        student1Token = jwtUtils.generateToken(student1.getEmail(), student1.getRole().name());
        student2Token = jwtUtils.generateToken(student2.getEmail(), student2.getRole().name());
        student3Token = jwtUtils.generateToken(student3.getEmail(), student3.getRole().name());

        group = groupService.createGroup(new CreateGroupRequest("Block B", "Hostel Block B", "BLK-B"));
        membershipService.addUserToGroup(group.getId(), student1.getId());

        StandardWebSocketClient standardWebSocketClient = new StandardWebSocketClient();
        stompClient = new WebSocketStompClient(standardWebSocketClient);
        stompClient.setMessageConverter(new MappingJackson2MessageConverter());
    }

    // ==========================================
    // 1. AUTHENTICATED WEBSOCKET CONNECTION TESTS
    // ==========================================

    @Test
    @DisplayName("Transport Security: Connect with valid JWT via Native WebSocket succeeds")
    void testConnect_WithValidJwt_NativeWebSocket_Success() throws Exception {
        String url = "ws://localhost:" + port + "/ws";
        StompSession session = stompClient.connectAsync(
                url,
                (WebSocketHttpHeaders) null,
                createAuthHeaders(student1Token),
                new StompSessionHandlerAdapter() {}
        ).get(5, TimeUnit.SECONDS);

        assertNotNull(session);
        assertTrue(session.isConnected(), "Native WebSocket STOMP session must be connected");
        session.disconnect();
    }

    @Test
    @DisplayName("Transport Security: Connect with valid JWT via SockJS fallback succeeds")
    void testConnect_WithValidJwt_SockJS_Success() throws Exception {
        List<Transport> transports = new ArrayList<>();
        transports.add(new WebSocketTransport(new StandardWebSocketClient()));
        SockJsClient sockJsClient = new SockJsClient(transports);

        WebSocketStompClient sockJsStompClient = new WebSocketStompClient(sockJsClient);
        sockJsStompClient.setMessageConverter(new MappingJackson2MessageConverter());

        String url = "http://localhost:" + port + "/ws";
        StompSession session = sockJsStompClient.connectAsync(
                url,
                (WebSocketHttpHeaders) null,
                createAuthHeaders(student1Token),
                new StompSessionHandlerAdapter() {}
        ).get(5, TimeUnit.SECONDS);

        assertNotNull(session);
        assertTrue(session.isConnected(), "SockJS STOMP session must be connected");
        session.disconnect();
    }

    @Test
    @DisplayName("Transport Security: Connect without JWT fails")
    void testConnect_WithoutJwt_Fails() {
        StompHeaders connectHeaders = new StompHeaders();
        String url = "ws://localhost:" + port + "/ws";

        assertThrows(ExecutionException.class, () ->
                stompClient.connectAsync(url, (WebSocketHttpHeaders) null, connectHeaders, new StompSessionHandlerAdapter() {}).get(5, TimeUnit.SECONDS));
    }

    @Test
    @DisplayName("Transport Security: Connect with malformed Authorization header fails")
    void testConnect_WithMalformedJwt_Fails() {
        String url = "ws://localhost:" + port + "/ws";

        // Missing "Bearer " prefix
        StompHeaders headersNoPrefix = new StompHeaders();
        headersNoPrefix.add("Authorization", student1Token);
        assertThrows(ExecutionException.class, () ->
                stompClient.connectAsync(url, (WebSocketHttpHeaders) null, headersNoPrefix, new StompSessionHandlerAdapter() {}).get(5, TimeUnit.SECONDS));

        // Empty token after "Bearer "
        StompHeaders headersEmptyToken = new StompHeaders();
        headersEmptyToken.add("Authorization", "Bearer ");
        assertThrows(ExecutionException.class, () ->
                stompClient.connectAsync(url, (WebSocketHttpHeaders) null, headersEmptyToken, new StompSessionHandlerAdapter() {}).get(5, TimeUnit.SECONDS));
    }

    @Test
    @DisplayName("Transport Security: Connect with invalid JWT fails")
    void testConnect_WithInvalidJwt_Fails() {
        StompHeaders connectHeaders = new StompHeaders();
        connectHeaders.add("Authorization", "Bearer invalid.jwt.token");
        String url = "ws://localhost:" + port + "/ws";

        assertThrows(ExecutionException.class, () ->
                stompClient.connectAsync(url, (WebSocketHttpHeaders) null, connectHeaders, new StompSessionHandlerAdapter() {}).get(5, TimeUnit.SECONDS));
    }

    @Test
    @DisplayName("Transport Security: Connect with expired JWT fails")
    void testConnect_WithExpiredJwt_Fails() {
        String expiredToken = generateExpiredToken(student1.getEmail(), student1.getRole().name());
        StompHeaders connectHeaders = new StompHeaders();
        connectHeaders.add("Authorization", "Bearer " + expiredToken);
        String url = "ws://localhost:" + port + "/ws";

        assertThrows(ExecutionException.class, () ->
                stompClient.connectAsync(url, (WebSocketHttpHeaders) null, connectHeaders, new StompSessionHandlerAdapter() {}).get(5, TimeUnit.SECONDS));
    }

    // ==========================================
    // 2. SUBSCRIPTION AUTHORIZATION TESTS
    // ==========================================

    @Test
    @DisplayName("Transport Security: Authorized private conversation participant can subscribe")
    void testSubscribe_AuthorizedPrivateConversation_Success() throws Exception {
        ConversationResponse conv = conversationService.createOrGetPrivateConversation(student2.getId(), student1.getEmail());

        CompletableFuture<Throwable> errorFuture = new CompletableFuture<>();
        StompSession session = stompClient.connectAsync(
                "ws://localhost:" + port + "/ws",
                (WebSocketHttpHeaders) null,
                createAuthHeaders(student1Token),
                createErrorHandler(errorFuture)
        ).get(5, TimeUnit.SECONDS);

        StompSession.Subscription subscription = session.subscribe("/topic/conversations/" + conv.getId(), new StompFrameHandler() {
            @Override
            public Type getPayloadType(StompHeaders headers) {
                return WebSocketMessagePayload.class;
            }

            @Override
            public void handleFrame(StompHeaders headers, Object payload) {}
        });

        assertNotNull(subscription);
        // Wait briefly to confirm no error was dispatched
        assertThrows(TimeoutException.class, () -> errorFuture.get(800, TimeUnit.MILLISECONDS));
        assertTrue(session.isConnected());
        session.disconnect();
    }

    @Test
    @DisplayName("Transport Security: Subscribe to unauthorized private conversation fails")
    void testSubscribe_UnauthorizedPrivateConversation_Fails() throws Exception {
        ConversationResponse conv = conversationService.createOrGetPrivateConversation(student2.getId(), student1.getEmail());

        CompletableFuture<Throwable> errorFuture = new CompletableFuture<>();
        StompSession session = stompClient.connectAsync(
                "ws://localhost:" + port + "/ws",
                (WebSocketHttpHeaders) null,
                createAuthHeaders(student3Token),
                createErrorHandler(errorFuture)
        ).get(5, TimeUnit.SECONDS);

        session.subscribe("/topic/conversations/" + conv.getId(), new StompFrameHandler() {
            @Override
            public Type getPayloadType(StompHeaders headers) {
                return WebSocketMessagePayload.class;
            }

            @Override
            public void handleFrame(StompHeaders headers, Object payload) {}
        });

        Throwable thrown = errorFuture.get(5, TimeUnit.SECONDS);
        assertNotNull(thrown, "Unauthorized subscription must trigger transport error or disconnect");
    }

    @Test
    @DisplayName("Transport Security: Active group member can subscribe to group conversation")
    void testSubscribe_ActiveGroupMember_Success() throws Exception {
        ConversationResponse groupConv = conversationService.getOrCreateGroupConversation(group.getId(), student1.getEmail());

        CompletableFuture<Throwable> errorFuture = new CompletableFuture<>();
        StompSession session = stompClient.connectAsync(
                "ws://localhost:" + port + "/ws",
                (WebSocketHttpHeaders) null,
                createAuthHeaders(student1Token),
                createErrorHandler(errorFuture)
        ).get(5, TimeUnit.SECONDS);

        StompSession.Subscription sub = session.subscribe("/topic/conversations/" + groupConv.getId(), new StompFrameHandler() {
            @Override
            public Type getPayloadType(StompHeaders headers) {
                return WebSocketMessagePayload.class;
            }

            @Override
            public void handleFrame(StompHeaders headers, Object payload) {}
        });

        assertNotNull(sub);
        assertThrows(TimeoutException.class, () -> errorFuture.get(800, TimeUnit.MILLISECONDS));
        assertTrue(session.isConnected());
        session.disconnect();
    }

    @Test
    @DisplayName("Transport Security: Former group member subscribe fails")
    void testSubscribe_FormerGroupMember_Fails() throws Exception {
        ConversationResponse groupConv = conversationService.getOrCreateGroupConversation(group.getId(), student1.getEmail());

        membershipService.removeUserFromGroup(group.getId(), student1.getId());

        CompletableFuture<Throwable> errorFuture = new CompletableFuture<>();
        StompSession session = stompClient.connectAsync(
                "ws://localhost:" + port + "/ws",
                (WebSocketHttpHeaders) null,
                createAuthHeaders(student1Token),
                createErrorHandler(errorFuture)
        ).get(5, TimeUnit.SECONDS);

        session.subscribe("/topic/conversations/" + groupConv.getId(), new StompFrameHandler() {
            @Override
            public Type getPayloadType(StompHeaders headers) {
                return WebSocketMessagePayload.class;
            }

            @Override
            public void handleFrame(StompHeaders headers, Object payload) {}
        });

        Throwable thrown = errorFuture.get(5, TimeUnit.SECONDS);
        assertNotNull(thrown);
    }

    @Test
    @DisplayName("Transport Security: Authorized group member can subscribe to group announcements")
    void testSubscribe_AuthorizedGroupAnnouncements_Success() throws Exception {
        CompletableFuture<Throwable> errorFuture = new CompletableFuture<>();
        StompSession session = stompClient.connectAsync(
                "ws://localhost:" + port + "/ws",
                (WebSocketHttpHeaders) null,
                createAuthHeaders(student1Token),
                createErrorHandler(errorFuture)
        ).get(5, TimeUnit.SECONDS);

        StompSession.Subscription sub = session.subscribe("/topic/groups/" + group.getId() + "/announcements", new StompFrameHandler() {
            @Override
            public Type getPayloadType(StompHeaders headers) {
                return AnnouncementResponse.class;
            }

            @Override
            public void handleFrame(StompHeaders headers, Object payload) {}
        });

        assertNotNull(sub);
        assertThrows(TimeoutException.class, () -> errorFuture.get(800, TimeUnit.MILLISECONDS));
        assertTrue(session.isConnected());
        session.disconnect();
    }

    @Test
    @DisplayName("Transport Security: Non-group member cannot subscribe to group announcements")
    void testSubscribe_UnauthorizedGroupAnnouncements_Fails() throws Exception {
        CompletableFuture<Throwable> errorFuture = new CompletableFuture<>();
        StompSession session = stompClient.connectAsync(
                "ws://localhost:" + port + "/ws",
                (WebSocketHttpHeaders) null,
                createAuthHeaders(student2Token),
                createErrorHandler(errorFuture)
        ).get(5, TimeUnit.SECONDS);

        session.subscribe("/topic/groups/" + group.getId() + "/announcements", new StompFrameHandler() {
            @Override
            public Type getPayloadType(StompHeaders headers) {
                return AnnouncementResponse.class;
            }

            @Override
            public void handleFrame(StompHeaders headers, Object payload) {}
        });

        Throwable thrown = errorFuture.get(5, TimeUnit.SECONDS);
        assertNotNull(thrown, "Non-group member subscription to announcements must fail");
    }

    @Test
    @DisplayName("Transport Security: Unauthorized user cannot subscribe to another user's private queue")
    void testSubscribe_AnotherUserPrivateQueue_Fails() throws Exception {
        CompletableFuture<Throwable> errorFuture = new CompletableFuture<>();
        StompSession session = stompClient.connectAsync(
                "ws://localhost:" + port + "/ws",
                (WebSocketHttpHeaders) null,
                createAuthHeaders(student1Token),
                createErrorHandler(errorFuture)
        ).get(5, TimeUnit.SECONDS);

        // Student 1 attempts to subscribe to Student 2's user destination
        session.subscribe("/user/" + student2.getEmail() + "/queue/messages", new StompFrameHandler() {
            @Override
            public Type getPayloadType(StompHeaders headers) {
                return Object.class;
            }

            @Override
            public void handleFrame(StompHeaders headers, Object payload) {}
        });

        Throwable thrown = errorFuture.get(5, TimeUnit.SECONDS);
        assertNotNull(thrown, "Subscribing to another user's private queue must fail");
    }

    @Test
    @DisplayName("Transport Security: Unknown or unsupported destinations fail closed")
    void testSubscribe_UnknownDestination_FailsClosed() throws Exception {
        CompletableFuture<Throwable> errorFuture = new CompletableFuture<>();
        StompSession session = stompClient.connectAsync(
                "ws://localhost:" + port + "/ws",
                (WebSocketHttpHeaders) null,
                createAuthHeaders(student1Token),
                createErrorHandler(errorFuture)
        ).get(5, TimeUnit.SECONDS);

        // Unknown arbitrary topic
        session.subscribe("/topic/admin/secret/data", new StompFrameHandler() {
            @Override
            public Type getPayloadType(StompHeaders headers) {
                return Object.class;
            }

            @Override
            public void handleFrame(StompHeaders headers, Object payload) {}
        });

        Throwable thrown = errorFuture.get(5, TimeUnit.SECONDS);
        assertNotNull(thrown, "Subscribing to unsupported destinations must fail closed");
    }

    // ==========================================
    // 3. IMPERSONATION PREVENTION & MESSAGE TESTS
    // ==========================================

    @Test
    @DisplayName("Transport Security: Client cannot impersonate another user via WebSocket")
    void testClientCannotImpersonateAnotherUser() throws Exception {
        ConversationResponse conv = conversationService.createOrGetPrivateConversation(student2.getId(), student1.getEmail());

        StompSession session = stompClient.connectAsync(
                "ws://localhost:" + port + "/ws",
                (WebSocketHttpHeaders) null,
                createAuthHeaders(student1Token),
                new StompSessionHandlerAdapter() {}
        ).get(5, TimeUnit.SECONDS);

        // Student 1 sends a message via /app/chat/{convId}/send
        session.send("/app/chat/" + conv.getId() + "/send", new SendMessageRequest("Authentic Student 1 message"));

        // Wait for persistence
        boolean persisted = false;
        for (int i = 0; i < 30; i++) {
            if (!messageRepository.findByConversationIdOrderByCreatedAtAsc(conv.getId()).isEmpty()) {
                persisted = true;
                break;
            }
            Thread.sleep(100);
        }

        assertTrue(persisted);
        var messages = messageRepository.findByConversationIdOrderByCreatedAtAsc(conv.getId());
        assertEquals(1, messages.size());
        // Verify sender is strictly Student 1, bound to authenticated Principal
        assertEquals(student1.getId(), messages.get(0).getSender().getId());
        userRepository.findById(messages.get(0).getSender().getId())
                .ifPresent(u -> assertEquals(student1.getEmail(), u.getEmail()));
        session.disconnect();
    }

    @Test
    @DisplayName("Transport: Send message over STOMP persists message to database")
    void testSendMessage_LiveTransport_PersistsMessage() throws Exception {
        ConversationResponse conv = conversationService.createOrGetPrivateConversation(student2.getId(), student1.getEmail());

        StompSession session = stompClient.connectAsync(
                "ws://localhost:" + port + "/ws",
                (WebSocketHttpHeaders) null,
                createAuthHeaders(student1Token),
                new StompSessionHandlerAdapter() {}
        ).get(5, TimeUnit.SECONDS);

        session.send("/app/chat/" + conv.getId() + "/send", new SendMessageRequest("Live message over WebSocket"));

        boolean persisted = false;
        for (int i = 0; i < 30; i++) {
            if (!messageRepository.findByConversationIdOrderByCreatedAtAsc(conv.getId()).isEmpty()) {
                persisted = true;
                break;
            }
            Thread.sleep(100);
        }

        assertTrue(persisted, "Message should be persisted to repository via WebSocket message handler");
        assertEquals("Live message over WebSocket",
                messageRepository.findByConversationIdOrderByCreatedAtAsc(conv.getId()).get(0).getContent());
        session.disconnect();
    }

    @Test
    @DisplayName("Transport: Mark as read over STOMP updates read timestamp")
    void testMarkAsRead_LiveTransport_UpdatesReadTimestamp() throws Exception {
        ConversationResponse conv = conversationService.createOrGetPrivateConversation(student2.getId(), student1.getEmail());
        conversationService.getConversationById(conv.getId(), student1.getEmail());

        StompSession session = stompClient.connectAsync(
                "ws://localhost:" + port + "/ws",
                (WebSocketHttpHeaders) null,
                createAuthHeaders(student2Token),
                new StompSessionHandlerAdapter() {}
        ).get(5, TimeUnit.SECONDS);

        session.send("/app/chat/" + conv.getId() + "/read", null);

        boolean readUpdated = false;
        for (int i = 0; i < 30; i++) {
            var pOpt = participantRepository.findByConversationIdAndUserId(conv.getId(), student2.getId());
            if (pOpt.isPresent() && pOpt.get().getLastReadAt() != null) {
                readUpdated = true;
                break;
            }
            Thread.sleep(100);
        }

        assertTrue(readUpdated, "Participant read timestamp should be updated via WebSocket read receipt handler");
        session.disconnect();
    }

    // ==========================================
    // HELPER METHODS
    // ==========================================

    private StompHeaders createAuthHeaders(String token) {
        StompHeaders headers = new StompHeaders();
        headers.add("Authorization", "Bearer " + token);
        return headers;
    }

    private StompSessionHandler createErrorHandler(CompletableFuture<Throwable> errorFuture) {
        return new StompSessionHandlerAdapter() {
            @Override
            public void handleException(StompSession s, StompCommand command, StompHeaders headers, byte[] payload, Throwable exception) {
                errorFuture.complete(exception);
            }

            @Override
            public void handleTransportError(StompSession s, Throwable exception) {
                errorFuture.complete(exception);
            }
        };
    }

    private String generateExpiredToken(String username, String role) {
        byte[] keyBytes = "HostelHubSecretKeyForJwtSigningMustBeAtLeast256BitsLongForHMACSHA256Security".getBytes(StandardCharsets.UTF_8);
        SecretKey key = Keys.hmacShaKeyFor(keyBytes);
        long now = System.currentTimeMillis();
        return Jwts.builder()
                .subject(username)
                .claim("role", role)
                .issuedAt(new Date(now - 100000))
                .expiration(new Date(now - 50000))
                .signWith(key, Jwts.SIG.HS256)
                .compact();
    }
}
