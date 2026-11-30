package com.hostelhub.service;

import com.hostelhub.dto.*;
import com.hostelhub.model.AnnouncementPriority;
import com.hostelhub.model.Role;
import com.hostelhub.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.access.AccessDeniedException;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class AnnouncementServiceTest {

    @Autowired
    private MessageRepository messageRepository;

    @Autowired
    private ConversationParticipantRepository participantRepository;

    @Autowired
    private ConversationRepository conversationRepository;

    @Autowired
    private AnnouncementRepository announcementRepository;

    @Autowired
    private ComplaintRepository complaintRepository;

    @Autowired
    private GroupMembershipRepository membershipRepository;

    @Autowired
    private HostelGroupRepository groupRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AnnouncementService announcementService;

    @Autowired
    private AuthService authService;

    @Autowired
    private HostelGroupService groupService;

    @Autowired
    private GroupMembershipService membershipService;

    private UserResponse warden1;
    private UserResponse warden2;
    private UserResponse student1;
    private UserResponse student2;
    private GroupResponse group;

    @BeforeEach
    void setUp() {
        messageRepository.deleteAll();
        participantRepository.deleteAll();
        conversationRepository.deleteAll();
        announcementRepository.deleteAll();
        complaintRepository.deleteAll();
        membershipRepository.deleteAll();
        groupRepository.deleteAll();
        userRepository.deleteAll();

        warden1 = authService.registerWithRole(new RegisterRequest("Warden Ramesh", "warden1@example.com", "Password123"), Role.WARDEN);
        warden2 = authService.registerWithRole(new RegisterRequest("Warden Suresh", "warden2@example.com", "Password123"), Role.WARDEN);
        student1 = authService.register(new RegisterRequest("Student Aman", "student1@example.com", "Password123"));
        student2 = authService.register(new RegisterRequest("Student Balram", "student2@example.com", "Password123"));

        group = groupService.createGroup(new CreateGroupRequest("Block B", "Boys Hostel Block B", "BLK-B"));
        membershipService.addUserToGroup(group.getId(), student1.getId());
        membershipService.addUserToGroup(group.getId(), warden1.getId());
    }

    @Test
    void testCreateAnnouncement_Warden_Success() {
        CreateAnnouncementRequest request = new CreateAnnouncementRequest(
                "Maintenance Tomorrow",
                "Water supply will be paused from 10am to 1pm",
                AnnouncementPriority.HIGH
        );

        AnnouncementResponse response = announcementService.createAnnouncement(group.getId(), request, warden1.getEmail());

        assertNotNull(response.getId());
        assertEquals("Maintenance Tomorrow", response.getTitle());
        assertEquals(AnnouncementPriority.HIGH, response.getPriority());
        assertEquals(group.getId(), response.getGroupId());
        assertEquals(warden1.getId(), response.getAuthorId());
        assertEquals("Warden Ramesh", response.getAuthorName());
        assertEquals("WARDEN", response.getAuthorRole());
    }

    @Test
    void testCreateAnnouncement_UnassignedWarden_Forbidden() {
        CreateAnnouncementRequest request = new CreateAnnouncementRequest(
                "Unauthorized Notice",
                "Warden 2 is not assigned to Block B",
                AnnouncementPriority.NORMAL
        );

        assertThrows(AccessDeniedException.class, () ->
                announcementService.createAnnouncement(group.getId(), request, warden2.getEmail()));
    }

    @Test
    void testCreateAnnouncement_Student_Forbidden() {
        CreateAnnouncementRequest request = new CreateAnnouncementRequest(
                "Student Notice",
                "Unofficial notice",
                AnnouncementPriority.NORMAL
        );

        assertThrows(AccessDeniedException.class, () ->
                announcementService.createAnnouncement(group.getId(), request, student1.getEmail()));
    }

    @Test
    void testGetAnnouncementsByGroup_MemberStudent_Success() {
        CreateAnnouncementRequest request = new CreateAnnouncementRequest("Exam Schedule", "Details attached", AnnouncementPriority.NORMAL);
        announcementService.createAnnouncement(group.getId(), request, warden1.getEmail());

        List<AnnouncementResponse> announcements = announcementService.getAnnouncementsByGroup(group.getId(), student1.getEmail());
        assertEquals(1, announcements.size());
        assertEquals("Exam Schedule", announcements.get(0).getTitle());
    }

    @Test
    void testGetAnnouncementsByGroup_NonMemberStudent_Forbidden() {
        CreateAnnouncementRequest request = new CreateAnnouncementRequest("Exam Schedule", "Details attached", AnnouncementPriority.NORMAL);
        announcementService.createAnnouncement(group.getId(), request, warden1.getEmail());

        // student2 is NOT a member of Block B
        assertThrows(AccessDeniedException.class, () ->
                announcementService.getAnnouncementsByGroup(group.getId(), student2.getEmail()));
    }

    @Test
    void testDeleteAnnouncement_WardenAuthor_Success() {
        CreateAnnouncementRequest request = new CreateAnnouncementRequest("Temp Notice", "Will delete", AnnouncementPriority.LOW);
        AnnouncementResponse created = announcementService.createAnnouncement(group.getId(), request, warden1.getEmail());

        assertDoesNotThrow(() -> announcementService.deleteAnnouncement(created.getId(), warden1.getEmail()));
        assertTrue(announcementRepository.findById(created.getId()).isEmpty());
    }

    @Test
    void testDeleteAnnouncement_OtherWarden_Forbidden() {
        CreateAnnouncementRequest request = new CreateAnnouncementRequest("Temp Notice", "Will delete", AnnouncementPriority.LOW);
        AnnouncementResponse created = announcementService.createAnnouncement(group.getId(), request, warden1.getEmail());

        // warden2 tries to delete announcement authored by warden1
        assertThrows(AccessDeniedException.class, () ->
                announcementService.deleteAnnouncement(created.getId(), warden2.getEmail()));
    }
}
