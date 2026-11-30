package com.hostelhub.dto;

import java.time.LocalDateTime;

public class ReadReceiptEvent {
    private Long conversationId;
    private Long readerId;
    private String readerName;
    private LocalDateTime readAt;

    public ReadReceiptEvent() {
    }

    public ReadReceiptEvent(Long conversationId, Long readerId, String readerName, LocalDateTime readAt) {
        this.conversationId = conversationId;
        this.readerId = readerId;
        this.readerName = readerName;
        this.readAt = readAt;
    }

    public Long getConversationId() {
        return conversationId;
    }

    public void setConversationId(Long conversationId) {
        this.conversationId = conversationId;
    }

    public Long getReaderId() {
        return readerId;
    }

    public void setReaderId(Long readerId) {
        this.readerId = readerId;
    }

    public String getReaderName() {
        return readerName;
    }

    public void setReaderName(String readerName) {
        this.readerName = readerName;
    }

    public LocalDateTime getReadAt() {
        return readAt;
    }

    public void setReadAt(LocalDateTime readAt) {
        this.readAt = readAt;
    }
}
