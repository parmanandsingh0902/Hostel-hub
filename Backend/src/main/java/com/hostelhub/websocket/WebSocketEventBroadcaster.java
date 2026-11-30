package com.hostelhub.websocket;

import com.hostelhub.event.AnnouncementCreatedEvent;
import com.hostelhub.event.ConversationReadEvent;
import com.hostelhub.event.MessageCreatedEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Centralized WebSocket event broadcaster.
 * Listens to domain events published by the service layer and broadcasts payloads
 * to the appropriate STOMP topics ONLY after successful database transaction commit.
 * When no transaction is active (or if a transaction rolls back), events are not broadcast.
 */
@Component
public class WebSocketEventBroadcaster {

    private static final Logger logger = LoggerFactory.getLogger(WebSocketEventBroadcaster.class);

    private final SimpMessagingTemplate messagingTemplate;

    public WebSocketEventBroadcaster(SimpMessagingTemplate messagingTemplate) {
        this.messagingTemplate = messagingTemplate;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void handleMessageCreated(MessageCreatedEvent event) {
        String destination = "/topic/conversations/" + event.getConversationId();
        logger.debug("Broadcasting message to destination: {}", destination);
        messagingTemplate.convertAndSend(destination, event.getPayload());
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void handleConversationRead(ConversationReadEvent event) {
        String destination = "/topic/conversations/" + event.getConversationId() + "/read";
        logger.debug("Broadcasting read receipt to destination: {}", destination);
        messagingTemplate.convertAndSend(destination, event.getReadReceiptEvent());
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void handleAnnouncementCreated(AnnouncementCreatedEvent event) {
        String destination = "/topic/groups/" + event.getGroupId() + "/announcements";
        logger.debug("Broadcasting announcement to destination: {}", destination);
        messagingTemplate.convertAndSend(destination, event.getAnnouncementResponse());
    }
}
