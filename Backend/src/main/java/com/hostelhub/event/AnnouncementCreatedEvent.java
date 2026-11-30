package com.hostelhub.event;

import com.hostelhub.dto.AnnouncementResponse;

public class AnnouncementCreatedEvent {
    private final Long groupId;
    private final AnnouncementResponse announcementResponse;

    public AnnouncementCreatedEvent(Long groupId, AnnouncementResponse announcementResponse) {
        this.groupId = groupId;
        this.announcementResponse = announcementResponse;
    }

    public Long getGroupId() {
        return groupId;
    }

    public AnnouncementResponse getAnnouncementResponse() {
        return announcementResponse;
    }
}
