package com.hostelhub.dto;

import com.hostelhub.model.ConversationType;
import java.time.LocalDateTime;

public class ConversationSummaryResponse {

    private Long id;
    private ConversationType type;
    private Long hostelGroupId;
    private String title;
    private String lastMessageContent;
    private LocalDateTime lastMessageTime;
    private long unreadCount;
    private LocalDateTime updatedAt;

    public ConversationSummaryResponse() {
    }

    public ConversationSummaryResponse(Long id, ConversationType type, Long hostelGroupId, String title, String lastMessageContent, LocalDateTime lastMessageTime, long unreadCount, LocalDateTime updatedAt) {
        this.id = id;
        this.type = type;
        this.hostelGroupId = hostelGroupId;
        this.title = title;
        this.lastMessageContent = lastMessageContent;
        this.lastMessageTime = lastMessageTime;
        this.unreadCount = unreadCount;
        this.updatedAt = updatedAt;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public ConversationType getType() {
        return type;
    }

    public void setType(ConversationType type) {
        this.type = type;
    }

    public Long getHostelGroupId() {
        return hostelGroupId;
    }

    public void setHostelGroupId(Long hostelGroupId) {
        this.hostelGroupId = hostelGroupId;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getLastMessageContent() {
        return lastMessageContent;
    }

    public void setLastMessageContent(String lastMessageContent) {
        this.lastMessageContent = lastMessageContent;
    }

    public LocalDateTime getLastMessageTime() {
        return lastMessageTime;
    }

    public void setLastMessageTime(LocalDateTime lastMessageTime) {
        this.lastMessageTime = lastMessageTime;
    }

    public long getUnreadCount() {
        return unreadCount;
    }

    public void setUnreadCount(long unreadCount) {
        this.unreadCount = unreadCount;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }
}
