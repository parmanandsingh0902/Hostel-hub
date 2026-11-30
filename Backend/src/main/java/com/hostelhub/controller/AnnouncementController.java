package com.hostelhub.controller;

import com.hostelhub.dto.AnnouncementResponse;
import com.hostelhub.dto.CreateAnnouncementRequest;
import com.hostelhub.service.AnnouncementService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
public class AnnouncementController {

    private final AnnouncementService announcementService;

    public AnnouncementController(AnnouncementService announcementService) {
        this.announcementService = announcementService;
    }

    @PostMapping("/api/groups/{groupId}/announcements")
    public ResponseEntity<AnnouncementResponse> createAnnouncement(
            @PathVariable Long groupId,
            @Valid @RequestBody CreateAnnouncementRequest request,
            Authentication authentication) {
        AnnouncementResponse response = announcementService.createAnnouncement(groupId, request, authentication.getName());
        return new ResponseEntity<>(response, HttpStatus.CREATED);
    }

    @GetMapping("/api/groups/{groupId}/announcements")
    public ResponseEntity<List<AnnouncementResponse>> getAnnouncementsByGroup(
            @PathVariable Long groupId,
            Authentication authentication) {
        List<AnnouncementResponse> announcements = announcementService.getAnnouncementsByGroup(groupId, authentication.getName());
        return ResponseEntity.ok(announcements);
    }

    @GetMapping("/api/announcements/{id}")
    public ResponseEntity<AnnouncementResponse> getAnnouncementById(
            @PathVariable Long id,
            Authentication authentication) {
        AnnouncementResponse response = announcementService.getAnnouncementById(id, authentication.getName());
        return ResponseEntity.ok(response);
    }

    @DeleteMapping("/api/announcements/{id}")
    public ResponseEntity<Void> deleteAnnouncement(
            @PathVariable Long id,
            Authentication authentication) {
        announcementService.deleteAnnouncement(id, authentication.getName());
        return ResponseEntity.noContent().build();
    }
}
