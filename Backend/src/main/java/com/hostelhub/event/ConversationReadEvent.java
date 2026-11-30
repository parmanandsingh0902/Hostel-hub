package com.hostelhub.event;

import com.hostelhub.dto.ReadReceiptEvent;

public class ConversationReadEvent {
    private final Long conversationId;
    private final ReadReceiptEvent readReceiptEvent;

    public ConversationReadEvent(Long conversationId, ReadReceiptEvent readReceiptEvent) {
        this.conversationId = conversationId;
        this.readReceiptEvent = readReceiptEvent;
    }

    public Long getConversationId() {
        return conversationId;
    }

    public ReadReceiptEvent getReadReceiptEvent() {
        return readReceiptEvent;
    }
}
