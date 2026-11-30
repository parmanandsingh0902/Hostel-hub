package com.hostelhub.event;

import com.hostelhub.dto.WebSocketMessagePayload;

public class MessageCreatedEvent {
    private final Long conversationId;
    private final WebSocketMessagePayload payload;

    public MessageCreatedEvent(Long conversationId, WebSocketMessagePayload payload) {
        this.conversationId = conversationId;
        this.payload = payload;
    }

    public Long getConversationId() {
        return conversationId;
    }

    public WebSocketMessagePayload getPayload() {
        return payload;
    }
}
