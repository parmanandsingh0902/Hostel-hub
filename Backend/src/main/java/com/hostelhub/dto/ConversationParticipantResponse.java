package com.hostelhub.dto;

import com.hostelhub.model.Role;
import java.time.LocalDateTime;

public class ConversationParticipantResponse {

    private Long userId;
    private String userName;
    private String userEmail;
    private Role userRole;
    private LocalDateTime joinedAt;
    private LocalDateTime lastReadAt;

    public ConversationParticipantResponse() {
    }

    public ConversationParticipantResponse(Long userId, String userName, String userEmail, Role userRole, LocalDateTime joinedAt, LocalDateTime lastReadAt) {
        this.userId = userId;
        this.userName = userName;
        this.userEmail = userEmail;
        this.userRole = userRole;
        this.joinedAt = joinedAt;
        this.lastReadAt = lastReadAt;
    }

    public Long getUserId() {
        return userId;
    }

    public void setUserId(Long userId) {
        this.userId = userId;
    }

    public String getUserName() {
        return userName;
    }

    public void setUserName(String userName) {
        this.userName = userName;
    }

    public String getUserEmail() {
        return userEmail;
    }

    public void setUserEmail(String userEmail) {
        this.userEmail = userEmail;
    }

    public Role getUserRole() {
        return userRole;
    }

    public void setUserRole(Role userRole) {
        this.userRole = userRole;
    }

    public LocalDateTime getJoinedAt() {
        return joinedAt;
    }

    public void setJoinedAt(LocalDateTime joinedAt) {
        this.joinedAt = joinedAt;
    }

    public LocalDateTime getLastReadAt() {
        return lastReadAt;
    }

    public void setLastReadAt(LocalDateTime lastReadAt) {
        this.lastReadAt = lastReadAt;
    }
}
