package com.hostelhub.websocket;

import com.hostelhub.dto.ErrorResponse;
import com.hostelhub.dto.SendMessageRequest;
import com.hostelhub.exception.ConversationNotFoundException;
import com.hostelhub.exception.UnauthorizedConversationAccessException;
import com.hostelhub.exception.UserNotFoundException;
import com.hostelhub.service.MessageService;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.messaging.handler.annotation.DestinationVariable;
import org.springframework.messaging.handler.annotation.MessageExceptionHandler;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Controller;

import java.security.Principal;
import java.time.LocalDateTime;
import java.util.List;

@Controller
public class ChatWebSocketController {

    private static final Logger logger = LoggerFactory.getLogger(ChatWebSocketController.class);

    private final MessageService messageService;
    private final SimpMessagingTemplate messagingTemplate;

    public ChatWebSocketController(MessageService messageService, SimpMessagingTemplate messagingTemplate) {
        this.messageService = messageService;
        this.messagingTemplate = messagingTemplate;
    }

    /**
     * Handles sending a message to a conversation over WebSocket.
     * Destination: /app/chat/{conversationId}/send
     */
    @MessageMapping("/chat/{conversationId}/send")
    public void sendMessage(
            @DestinationVariable Long conversationId,
            @Valid @Payload SendMessageRequest request,
            Principal principal) {

        if (principal == null || principal.getName() == null) {
            logger.warn("WebSocket send message rejected: Missing authenticated Principal");
            throw new AccessDeniedException("User must be authenticated to send messages");
        }

        if (conversationId == null) {
            throw new IllegalArgumentException("Conversation ID must not be null");
        }

        if (request == null || request.getContent() == null || request.getContent().trim().isEmpty()) {
            throw new IllegalArgumentException("Message content must not be blank");
        }

        if (request.getContent().length() > 2000) {
            throw new IllegalArgumentException("Message content must not exceed 2000 characters");
        }

        // Sender identity is strictly derived from the authenticated principal
        messageService.sendMessage(conversationId, request, principal.getName());
    }

    /**
     * Handles marking a conversation as read by the authenticated user.
     * Destination: /app/chat/{conversationId}/read
     */
    @MessageMapping("/chat/{conversationId}/read")
    public void markAsRead(
            @DestinationVariable Long conversationId,
            Principal principal) {

        if (principal == null || principal.getName() == null) {
            logger.warn("WebSocket mark as read rejected: Missing authenticated Principal");
            throw new AccessDeniedException("User must be authenticated to mark messages as read");
        }

        if (conversationId == null) {
            throw new IllegalArgumentException("Conversation ID must not be null");
        }

        // Reader identity is strictly derived from the authenticated principal
        messageService.markConversationAsRead(conversationId, principal.getName());
    }

    /**
     * Handles exceptions occurring during WebSocket message processing and routes
     * formatted error responses to the caller's private /user/queue/errors destination.
     */
    @MessageExceptionHandler
    public void handleMessagingException(Exception ex, Principal principal) {
        logger.error("Error processing WebSocket message: {}", ex.getMessage());

        if (principal != null && principal.getName() != null) {
            int status = resolveStatus(ex);
            String errorType = resolveErrorType(ex);
            String message = resolveMessage(ex);

            ErrorResponse errorResponse = new ErrorResponse(
                    LocalDateTime.now(),
                    status,
                    errorType,
                    message,
                    List.of(message)
            );

            messagingTemplate.convertAndSendToUser(principal.getName(), "/queue/errors", errorResponse);
        }
    }

    private int resolveStatus(Exception ex) {
        if (ex instanceof UnauthorizedConversationAccessException || ex instanceof AccessDeniedException) {
            return 403;
        } else if (ex instanceof ConversationNotFoundException || ex instanceof UserNotFoundException) {
            return 404;
        } else if (ex instanceof IllegalArgumentException) {
            return 400;
        }
        return 500;
    }

    private String resolveErrorType(Exception ex) {
        if (ex instanceof UnauthorizedConversationAccessException || ex instanceof AccessDeniedException) {
            return "Forbidden";
        } else if (ex instanceof ConversationNotFoundException || ex instanceof UserNotFoundException) {
            return "Not Found";
        } else if (ex instanceof IllegalArgumentException) {
            return "Bad Request";
        }
        return "Internal Server Error";
    }

    private String resolveMessage(Exception ex) {
        if (ex instanceof UnauthorizedConversationAccessException
                || ex instanceof AccessDeniedException
                || ex instanceof ConversationNotFoundException
                || ex instanceof IllegalArgumentException) {
            return ex.getMessage();
        }
        return "An error occurred while processing your message";
    }
}
