package com.hostelhub.dto;

import com.hostelhub.model.AnnouncementPriority;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public class CreateAnnouncementRequest {

    @NotBlank(message = "Announcement title must not be blank")
    @Size(max = 255, message = "Announcement title must not exceed 255 characters")
    private String title;

    @NotBlank(message = "Announcement content must not be blank")
    @Size(max = 3000, message = "Announcement content must not exceed 3000 characters")
    private String content;

    private AnnouncementPriority priority;

    public CreateAnnouncementRequest() {
    }

    public CreateAnnouncementRequest(String title, String content, AnnouncementPriority priority) {
        this.title = title;
        this.content = content;
        this.priority = priority;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getContent() {
        return content;
    }

    public void setContent(String content) {
        this.content = content;
    }

    public AnnouncementPriority getPriority() {
        return priority;
    }

    public void setPriority(AnnouncementPriority priority) {
        this.priority = priority;
    }
}
