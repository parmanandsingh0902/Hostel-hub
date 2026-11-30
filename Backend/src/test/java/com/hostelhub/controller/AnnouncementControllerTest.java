package com.hostelhub.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.hostelhub.dto.CreateAnnouncementRequest;
import com.hostelhub.dto.CreateGroupRequest;
import com.hostelhub.dto.RegisterRequest;
import com.hostelhub.model.AnnouncementPriority;
import com.hostelhub.model.Role;
import com.hostelhub.repository.*;
import com.hostelhub.security.JwtUtils;
import com.hostelhub.service.AuthService;
import com.hostelhub.service.GroupMembershipService;
import com.hostelhub.service.HostelGroupService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class AnnouncementControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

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
    private AuthService authService;

    @Autowired
    private HostelGroupService groupService;

    @Autowired
    private GroupMembershipService membershipService;

    @Autowired
    private JwtUtils jwtUtils;

    private String wardenToken;
    private String unassignedWardenToken;
    private String studentToken;
    private Long groupId;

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

        var warden = authService.registerWithRole(new RegisterRequest("Warden Sharma", "warden@example.com", "Password123"), Role.WARDEN);
        authService.registerWithRole(new RegisterRequest("Warden Unassigned", "unassigned@example.com", "Password123"), Role.WARDEN);
        var student = authService.register(new RegisterRequest("Student Aman", "student@example.com", "Password123"));

        wardenToken = jwtUtils.generateToken("warden@example.com", Role.WARDEN.name());
        unassignedWardenToken = jwtUtils.generateToken("unassigned@example.com", Role.WARDEN.name());
        studentToken = jwtUtils.generateToken("student@example.com", Role.STUDENT.name());

        var group = groupService.createGroup(new CreateGroupRequest("Wing D", "Wing D Block", "WING-D"));
        groupId = group.getId();
        membershipService.addUserToGroup(groupId, student.getId());
        membershipService.addUserToGroup(groupId, warden.getId());
    }

    @Test
    void testCreateAnnouncement_Warden_Success() throws Exception {
        CreateAnnouncementRequest request = new CreateAnnouncementRequest(
                "Hostel Night Event",
                "Annual hostel night dinner on Friday",
                AnnouncementPriority.HIGH
        );

        mockMvc.perform(post("/api/groups/" + groupId + "/announcements")
                        .header("Authorization", "Bearer " + wardenToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").exists())
                .andExpect(jsonPath("$.title").value("Hostel Night Event"))
                .andExpect(jsonPath("$.priority").value("HIGH"))
                .andExpect(jsonPath("$.authorName").value("Warden Sharma"));
    }

    @Test
    void testCreateAnnouncement_UnassignedWarden_Forbidden403() throws Exception {
        CreateAnnouncementRequest request = new CreateAnnouncementRequest(
                "Unassigned Warden Notice",
                "Content",
                AnnouncementPriority.NORMAL
        );

        mockMvc.perform(post("/api/groups/" + groupId + "/announcements")
                        .header("Authorization", "Bearer " + unassignedWardenToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.error").value("Forbidden"));
    }

    @Test
    void testCreateAnnouncement_Student_Forbidden403() throws Exception {
        CreateAnnouncementRequest request = new CreateAnnouncementRequest(
                "Unauthorized Notice",
                "Content",
                AnnouncementPriority.NORMAL
        );

        mockMvc.perform(post("/api/groups/" + groupId + "/announcements")
                        .header("Authorization", "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.error").value("Forbidden"));
    }

    @Test
    void testGetAnnouncementsAndGetById_Success() throws Exception {
        CreateAnnouncementRequest request = new CreateAnnouncementRequest("Sports Day", "Notice", AnnouncementPriority.NORMAL);
        MvcResult postResult = mockMvc.perform(post("/api/groups/" + groupId + "/announcements")
                        .header("Authorization", "Bearer " + wardenToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andReturn();

        long announcementId = objectMapper.readTree(postResult.getResponse().getContentAsString()).get("id").asLong();

        // Get group announcements by student
        mockMvc.perform(get("/api/groups/" + groupId + "/announcements")
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$[0].title").value("Sports Day"));

        // Get by ID
        mockMvc.perform(get("/api/announcements/" + announcementId)
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(announcementId))
                .andExpect(jsonPath("$.title").value("Sports Day"));

        // Delete by Warden
        mockMvc.perform(delete("/api/announcements/" + announcementId)
                        .header("Authorization", "Bearer " + wardenToken))
                .andExpect(status().isNoContent());
    }
}
