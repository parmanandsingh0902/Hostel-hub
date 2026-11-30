package com.hostelhub.security;

import com.hostelhub.dto.*;
import com.hostelhub.exception.UnauthorizedConversationAccessException;
import com.hostelhub.model.*;
import com.hostelhub.repository.*;
import com.hostelhub.service.AuthService;
import com.hostelhub.service.ConversationService;
import com.hostelhub.service.GroupMembershipService;
import com.hostelhub.service.HostelGroupService;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.messaging.Message;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.test.util.ReflectionTestUtils;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.security.Principal;
import java.util.Date;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class WebSocketAuthChannelInterceptorTest {

    @Autowired
    private WebSocketAuthChannelInterceptor interceptor;

    @Autowired
    private JwtUtils jwtUtils;

    @Autowired
    private CustomUserDetailsService userDetailsService;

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

    private String student1Token;
    private String student3Token;
    private String wardenToken;
    private String adminToken;

    private GroupResponse testGroup;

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

        // 1. Register users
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

        // 2. Tokens
        student1Token = jwtUtils.generateToken(student1.getEmail(), student1.getRole().name());
        student3Token = jwtUtils.generateToken(student3.getEmail(), student3.getRole().name());
        wardenToken = jwtUtils.generateToken(warden.getEmail(), warden.getRole().name());
        adminToken = jwtUtils.generateToken(admin.getEmail(), admin.getRole().name());

        // 3. Create Group
        testGroup = groupService.createGroup(new CreateGroupRequest("Block A", "Hostel Block A", "BLK-A"));
    }

    private String generateExpiredToken(String username, String role) {
        String secret = (String) ReflectionTestUtils.getField(jwtUtils, "jwtSecret");
        Date now = new Date(System.currentTimeMillis() - 100000);
        Date expiryDate = new Date(System.currentTimeMillis() - 50000);
        SecretKey key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        return Jwts.builder()
                .subject(username)
                .claim("role", role)
                .issuedAt(now)
                .expiration(expiryDate)
                .signWith(key, Jwts.SIG.HS256)
                .compact();
    }

    private Principal createPrincipal(User user) {
        UserDetails userDetails = userDetailsService.loadUserByUsername(user.getEmail());
        return new UsernamePasswordAuthenticationToken(userDetails, null, userDetails.getAuthorities());
    }

    // ==========================================
    // STOMP CONNECT TESTS
    // ==========================================

    @Test
    @DisplayName("1. CONNECT: Valid JWT accepted")
    void testConnect_ValidJwt_Accepted() {
        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.CONNECT);
        accessor.setLeaveMutable(true);
        accessor.setNativeHeader("Authorization", "Bearer " + student1Token);
        Message<?> message = MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());

        Message<?> result = interceptor.preSend(message, null);

        assertNotNull(result);
        StompHeaderAccessor resultAccessor = StompHeaderAccessor.wrap(result);
        assertNotNull(resultAccessor.getUser());
        assertEquals(student1.getEmail(), resultAccessor.getUser().getName());
    }

    @Test
    @DisplayName("2. CONNECT: Missing JWT rejected")
    void testConnect_MissingJwt_Rejected() {
        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.CONNECT);
        Message<?> message = MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());

        assertThrows(BadCredentialsException.class, () -> interceptor.preSend(message, null));
    }

    @Test
    @DisplayName("3. CONNECT: Malformed Bearer header rejected")
    void testConnect_MalformedBearerHeader_Rejected() {
        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.CONNECT);
        accessor.setNativeHeader("Authorization", "Basic some-credentials");
        Message<?> message = MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());

        assertThrows(BadCredentialsException.class, () -> interceptor.preSend(message, null));
    }

    @Test
    @DisplayName("4. CONNECT: Invalid JWT rejected")
    void testConnect_InvalidJwt_Rejected() {
        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.CONNECT);
        accessor.setNativeHeader("Authorization", "Bearer invalid.jwt.token");
        Message<?> message = MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());

        assertThrows(BadCredentialsException.class, () -> interceptor.preSend(message, null));
    }

    @Test
    @DisplayName("5. CONNECT: Expired JWT rejected")
    void testConnect_ExpiredJwt_Rejected() {
        String expiredToken = generateExpiredToken(student1.getEmail(), student1.getRole().name());
        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.CONNECT);
        accessor.setNativeHeader("Authorization", "Bearer " + expiredToken);
        Message<?> message = MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());

        assertThrows(BadCredentialsException.class, () -> interceptor.preSend(message, null));
    }

    @Test
    @DisplayName("6. CONNECT: Principal identity correctly established")
    void testConnect_PrincipalIdentityEstablished() {
        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.CONNECT);
        accessor.setLeaveMutable(true);
        accessor.setNativeHeader("Authorization", "Bearer " + student1Token);
        Message<?> message = MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());

        Message<?> result = interceptor.preSend(message, null);

        StompHeaderAccessor resultAccessor = StompHeaderAccessor.wrap(result);
        Principal principal = resultAccessor.getUser();
        assertNotNull(principal);
        assertTrue(principal instanceof UsernamePasswordAuthenticationToken);
        assertEquals(student1.getEmail(), principal.getName());
        assertEquals("ROLE_STUDENT", ((UsernamePasswordAuthenticationToken) principal).getAuthorities().iterator().next().getAuthority());
    }

    // ==========================================
    // STOMP SUBSCRIBE TESTS
    // ==========================================

    @Test
    @DisplayName("7. SUBSCRIBE: Private conversation participant allowed")
    void testSubscribe_PrivateConversation_Participant_Allowed() {
        ConversationResponse conv = conversationService.createOrGetPrivateConversation(student2.getId(), student1.getEmail());

        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        accessor.setDestination("/topic/conversations/" + conv.getId());
        accessor.setUser(createPrincipal(student1));
        Message<?> message = MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());

        Message<?> result = interceptor.preSend(message, null);
        assertNotNull(result);
    }

    @Test
    @DisplayName("8. SUBSCRIBE: Private conversation nonparticipant denied")
    void testSubscribe_PrivateConversation_Nonparticipant_Denied() {
        ConversationResponse conv = conversationService.createOrGetPrivateConversation(student2.getId(), student1.getEmail());

        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        accessor.setDestination("/topic/conversations/" + conv.getId());
        accessor.setUser(createPrincipal(student3)); // Student 3 is not a participant
        Message<?> message = MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());

        assertThrows(UnauthorizedConversationAccessException.class, () -> interceptor.preSend(message, null));
    }

    @Test
    @DisplayName("9. SUBSCRIBE: Active group member allowed")
    void testSubscribe_GroupConversation_ActiveMember_Allowed() {
        membershipService.addUserToGroup(testGroup.getId(), student1.getId());
        ConversationResponse groupConv = conversationService.getOrCreateGroupConversation(testGroup.getId(), student1.getEmail());

        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        accessor.setDestination("/topic/conversations/" + groupConv.getId());
        accessor.setUser(createPrincipal(student1));
        Message<?> message = MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());

        Message<?> result = interceptor.preSend(message, null);
        assertNotNull(result);
    }

    @Test
    @DisplayName("10. SUBSCRIBE: Former group member denied")
    void testSubscribe_GroupConversation_FormerMember_Denied() {
        membershipService.addUserToGroup(testGroup.getId(), student1.getId());
        ConversationResponse groupConv = conversationService.getOrCreateGroupConversation(testGroup.getId(), student1.getEmail());

        // Remove student 1 from the group
        membershipService.removeUserFromGroup(testGroup.getId(), student1.getId());

        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        accessor.setDestination("/topic/conversations/" + groupConv.getId());
        accessor.setUser(createPrincipal(student1));
        Message<?> message = MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());

        assertThrows(UnauthorizedConversationAccessException.class, () -> interceptor.preSend(message, null));
    }

    @Test
    @DisplayName("11. SUBSCRIBE: Student outside announcement group denied")
    void testSubscribe_Announcement_StudentOutsideGroup_Denied() {
        // student 1 is not a member of testGroup
        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        accessor.setDestination("/topic/groups/" + testGroup.getId() + "/announcements");
        accessor.setUser(createPrincipal(student1));
        Message<?> message = MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());

        assertThrows(AccessDeniedException.class, () -> interceptor.preSend(message, null));
    }

    @Test
    @DisplayName("12. SUBSCRIBE: Authorized student announcement subscription allowed")
    void testSubscribe_Announcement_AuthorizedStudent_Allowed() {
        membershipService.addUserToGroup(testGroup.getId(), student1.getId());

        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        accessor.setDestination("/topic/groups/" + testGroup.getId() + "/announcements");
        accessor.setUser(createPrincipal(student1));
        Message<?> message = MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());

        Message<?> result = interceptor.preSend(message, null);
        assertNotNull(result);
    }

    @Test
    @DisplayName("13. SUBSCRIBE: Unauthorized WARDEN group subscription denied")
    void testSubscribe_Announcement_UnauthorizedWarden_Denied() {
        // Warden is not assigned to testGroup
        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        accessor.setDestination("/topic/groups/" + testGroup.getId() + "/announcements");
        accessor.setUser(createPrincipal(warden));
        Message<?> message = MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());

        assertThrows(AccessDeniedException.class, () -> interceptor.preSend(message, null));
    }

    @Test
    @DisplayName("14. SUBSCRIBE: Authorized WARDEN subscription follows current assignment policy")
    void testSubscribe_Announcement_AuthorizedWarden_Allowed() {
        membershipService.addUserToGroup(testGroup.getId(), warden.getId());

        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        accessor.setDestination("/topic/groups/" + testGroup.getId() + "/announcements");
        accessor.setUser(createPrincipal(warden));
        Message<?> message = MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());

        Message<?> result = interceptor.preSend(message, null);
        assertNotNull(result);
    }

    @Test
    @DisplayName("15. SUBSCRIBE: ADMIN behavior follows existing administrative authorization policy")
    void testSubscribe_Announcement_Admin_Allowed() {
        // Admin is not assigned to group, but has administrative permission
        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        accessor.setDestination("/topic/groups/" + testGroup.getId() + "/announcements");
        accessor.setUser(createPrincipal(admin));
        Message<?> message = MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());

        Message<?> result = interceptor.preSend(message, null);
        assertNotNull(result);
    }

    @Test
    @DisplayName("16. SUBSCRIBE: User error queue access restricted appropriately")
    void testSubscribe_UserErrorQueue_AccessRestricted() {
        // Own user error queue is allowed
        StompHeaderAccessor ownQueueAccessor = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        ownQueueAccessor.setDestination("/user/queue/errors");
        ownQueueAccessor.setUser(createPrincipal(student1));
        Message<?> ownMessage = MessageBuilder.createMessage(new byte[0], ownQueueAccessor.getMessageHeaders());

        Message<?> ownResult = interceptor.preSend(ownMessage, null);
        assertNotNull(ownResult);

        // Subscribing to someone else's user queue is denied
        StompHeaderAccessor otherQueueAccessor = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        otherQueueAccessor.setDestination("/user/victim@example.com/queue/errors");
        otherQueueAccessor.setUser(createPrincipal(student1));
        Message<?> otherMessage = MessageBuilder.createMessage(new byte[0], otherQueueAccessor.getMessageHeaders());

        assertThrows(AccessDeniedException.class, () -> interceptor.preSend(otherMessage, null));
    }

    @Test
    @DisplayName("17. SUBSCRIBE: Unsupported destination denied")
    void testSubscribe_UnsupportedDestination_Denied() {
        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        accessor.setDestination("/topic/unknown/random/channel");
        accessor.setUser(createPrincipal(student1));
        Message<?> message = MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());

        assertThrows(AccessDeniedException.class, () -> interceptor.preSend(message, null));
    }
}
