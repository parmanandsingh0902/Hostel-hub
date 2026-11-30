package com.hostelhub.security;

import com.hostelhub.exception.ConversationNotFoundException;
import com.hostelhub.exception.GroupNotFoundException;
import com.hostelhub.exception.UserNotFoundException;
import com.hostelhub.model.Conversation;
import com.hostelhub.model.Role;
import com.hostelhub.model.User;
import com.hostelhub.repository.ConversationRepository;
import com.hostelhub.repository.GroupMembershipRepository;
import com.hostelhub.repository.HostelGroupRepository;
import com.hostelhub.repository.UserRepository;
import com.hostelhub.service.ConversationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Component;

import java.security.Principal;

@Component
public class WebSocketAuthChannelInterceptor implements ChannelInterceptor {

    private static final Logger logger = LoggerFactory.getLogger(WebSocketAuthChannelInterceptor.class);

    private final JwtUtils jwtUtils;
    private final CustomUserDetailsService userDetailsService;
    private final UserRepository userRepository;
    private final ConversationRepository conversationRepository;
    private final ConversationService conversationService;
    private final GroupMembershipRepository membershipRepository;
    private final HostelGroupRepository groupRepository;

    public WebSocketAuthChannelInterceptor(JwtUtils jwtUtils,
                                           CustomUserDetailsService userDetailsService,
                                           UserRepository userRepository,
                                           ConversationRepository conversationRepository,
                                           ConversationService conversationService,
                                           GroupMembershipRepository membershipRepository,
                                           HostelGroupRepository groupRepository) {
        this.jwtUtils = jwtUtils;
        this.userDetailsService = userDetailsService;
        this.userRepository = userRepository;
        this.conversationRepository = conversationRepository;
        this.conversationService = conversationService;
        this.membershipRepository = membershipRepository;
        this.groupRepository = groupRepository;
    }

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (accessor == null) {
            return message;
        }

        StompHeaderAccessor mutableAccessor = accessor.isMutable() ? accessor : StompHeaderAccessor.wrap(message);

        if (StompCommand.CONNECT.equals(mutableAccessor.getCommand())) {
            authenticateConnect(mutableAccessor);
            if (!accessor.isMutable()) {
                return MessageBuilder.createMessage(message.getPayload(), mutableAccessor.getMessageHeaders());
            }
        } else if (StompCommand.SUBSCRIBE.equals(mutableAccessor.getCommand())) {
            authorizeSubscribe(mutableAccessor);
        }

        return message;
    }

    private void authenticateConnect(StompHeaderAccessor accessor) {
        String authHeader = accessor.getFirstNativeHeader("Authorization");
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            logger.warn("STOMP CONNECT rejected: Missing or invalid Authorization header");
            throw new BadCredentialsException("Missing or invalid Authorization header in STOMP CONNECT");
        }

        String token = authHeader.substring(7).trim();
        if (token.isEmpty() || !jwtUtils.validateJwtToken(token)) {
            logger.warn("STOMP CONNECT rejected: Invalid or expired JWT token");
            throw new BadCredentialsException("Invalid or expired JWT token in STOMP CONNECT");
        }

        String username = jwtUtils.getUsernameFromJwtToken(token);
        UserDetails userDetails = userDetailsService.loadUserByUsername(username);

        UsernamePasswordAuthenticationToken authentication =
                new UsernamePasswordAuthenticationToken(userDetails, null, userDetails.getAuthorities());

        accessor.setUser(authentication);
        logger.info("STOMP CONNECT authenticated for user: {}", maskIdentifier(username));
    }

    private void authorizeSubscribe(StompHeaderAccessor accessor) {
        Principal principal = accessor.getUser();
        if (principal == null || principal.getName() == null) {
            logger.warn("STOMP SUBSCRIBE rejected: Unauthenticated user");
            throw new AccessDeniedException("User must be authenticated to subscribe");
        }

        String destination = accessor.getDestination();
        if (destination == null || destination.trim().isEmpty()) {
            logger.warn("STOMP SUBSCRIBE rejected: Null or empty destination");
            throw new AccessDeniedException("Destination cannot be empty");
        }

        User user = userRepository.findByEmail(principal.getName())
                .orElseThrow(() -> new UserNotFoundException("User not found: " + principal.getName()));

        // 1. Authorize conversation topic subscriptions: /topic/conversations/{id} or /topic/conversations/{id}/read
        if (destination.startsWith("/topic/conversations/")) {
            String rest = destination.substring("/topic/conversations/".length());
            String[] parts = rest.split("/");
            if (parts.length == 0 || parts.length > 2 || (parts.length == 2 && !"read".equals(parts[1]))) {
                logger.warn("STOMP SUBSCRIBE rejected: Unsupported conversation destination: {}", destination);
                throw new AccessDeniedException("Unsupported conversation destination: " + destination);
            }

            try {
                Long conversationId = Long.parseLong(parts[0]);
                Conversation conversation = conversationRepository.findById(conversationId)
                        .orElseThrow(() -> new ConversationNotFoundException("Conversation not found with ID: " + conversationId));

                conversationService.validateAccess(conversation, user);
                return;
            } catch (NumberFormatException e) {
                logger.warn("STOMP SUBSCRIBE rejected: Invalid conversation ID: {}", parts[0]);
                throw new AccessDeniedException("Invalid conversation ID in destination: " + destination);
            }
        }

        // 2. Authorize announcement topic subscriptions: /topic/groups/{groupId}/announcements
        if (destination.startsWith("/topic/groups/")) {
            String rest = destination.substring("/topic/groups/".length());
            String[] parts = rest.split("/");
            if (parts.length != 2 || !"announcements".equals(parts[1])) {
                logger.warn("STOMP SUBSCRIBE rejected: Unsupported group destination: {}", destination);
                throw new AccessDeniedException("Unsupported group destination: " + destination);
            }

            try {
                Long groupId = Long.parseLong(parts[0]);
                if (!groupRepository.existsById(groupId)) {
                    throw new GroupNotFoundException("Hostel group not found with ID: " + groupId);
                }

                // ADMIN has full administrative access
                if (user.getRole() == Role.ADMIN) {
                    return;
                }

                // STUDENT and WARDEN must be members/assigned to the group
                boolean isMemberOrAssigned = membershipRepository.existsByUserIdAndGroupId(user.getId(), groupId);
                if (!isMemberOrAssigned) {
                    logger.warn("STOMP SUBSCRIBE rejected: User ID {} ({}) is not member/assigned to group {}",
                            user.getId(), user.getRole(), groupId);
                    throw new AccessDeniedException("Access denied: Not authorized for hostel group announcements");
                }
                return;
            } catch (NumberFormatException e) {
                logger.warn("STOMP SUBSCRIBE rejected: Invalid group ID: {}", parts[0]);
                throw new AccessDeniedException("Invalid group ID in destination: " + destination);
            }
        }

        // 3. Authorize user-specific error queue: /user/queue/errors
        if (destination.equals("/user/queue/errors") || destination.equals("/user/queue/errors/")) {
            return;
        }

        if (destination.startsWith("/user/")) {
            String userPrefix = "/user/" + principal.getName() + "/";
            if (destination.startsWith(userPrefix)) {
                return;
            }
            logger.warn("STOMP SUBSCRIBE rejected: User ID {} attempted to subscribe to other user's destination: {}",
                    user.getId(), destination);
            throw new AccessDeniedException("Access denied: Cannot subscribe to another user's private queue");
        }

        // 4. Reject all other destinations
        logger.warn("STOMP SUBSCRIBE rejected: Unsupported destination: {}", destination);
        throw new AccessDeniedException("Access denied: Unsupported subscription destination: " + destination);
    }

    private String maskIdentifier(String identifier) {
        if (identifier == null) {
            return "unknown";
        }
        int atIdx = identifier.indexOf('@');
        if (atIdx > 1) {
            return identifier.charAt(0) + "***" + identifier.substring(atIdx);
        }
        return identifier.length() > 2 ? identifier.substring(0, 2) + "***" : "***";
    }
}
