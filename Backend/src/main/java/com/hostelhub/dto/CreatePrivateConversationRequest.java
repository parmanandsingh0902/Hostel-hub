package com.hostelhub.dto;

import jakarta.validation.constraints.NotNull;

public class CreatePrivateConversationRequest {

    @NotNull(message = "Recipient user ID is required")
    private Long recipientId;

    public CreatePrivateConversationRequest() {
    }

    public CreatePrivateConversationRequest(Long recipientId) {
        this.recipientId = recipientId;
    }

    public Long getRecipientId() {
        return recipientId;
    }

    public void setRecipientId(Long recipientId) {
        this.recipientId = recipientId;
    }
}
