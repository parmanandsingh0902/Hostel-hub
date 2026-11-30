package com.hostelhub.dto;

import com.hostelhub.model.ConversationType;
import java.time.LocalDateTime;
import java.util.List;

public class ConversationResponse {

    private Long id;
    private ConversationType type;
    private Long hostelGroupId;
    private String hostelGroupName;
    private String title;
    private List<ConversationParticipantResponse> participants;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public ConversationResponse() {
    }

    public ConversationResponse(Long id, ConversationType type, Long hostelGroupId, String hostelGroupName, String title, List<ConversationParticipantResponse> participants, LocalDateTime createdAt, LocalDateTime updatedAt) {
        this.id = id;
        this.type = type;
        this.hostelGroupId = hostelGroupId;
        this.hostelGroupName = hostelGroupName;
        this.title = title;
        this.participants = participants;
        this.createdAt = createdAt;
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

    public String getHostelGroupName() {
        return hostelGroupName;
    }

    public void setHostelGroupName(String hostelGroupName) {
        this.hostelGroupName = hostelGroupName;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public List<ConversationParticipantResponse> getParticipants() {
        return participants;
    }

    public void setParticipants(List<ConversationParticipantResponse> participants) {
        this.participants = participants;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }
}
