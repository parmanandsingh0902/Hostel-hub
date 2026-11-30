package com.hostelhub.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.hostelhub.dto.*;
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
class ConversationControllerTest {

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

    private String student1Token;
    private String student2Token;
    private Long student1Id;
    private Long student2Id;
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

        var s1 = authService.register(new RegisterRequest("Student One", "s1@example.com", "Password123"));
        var s2 = authService.register(new RegisterRequest("Student Two", "s2@example.com", "Password123"));
        student1Id = s1.getId();
        student2Id = s2.getId();

        student1Token = jwtUtils.generateToken("s1@example.com", Role.STUDENT.name());
        student2Token = jwtUtils.generateToken("s2@example.com", Role.STUDENT.name());

        var group = groupService.createGroup(new CreateGroupRequest("Wing C", "Wing C Hostel", "WING-C"));
        groupId = group.getId();
        membershipService.addUserToGroup(groupId, s1.getId());
    }

    @Test
    void testCreatePrivateConversation_Success() throws Exception {
        CreatePrivateConversationRequest request = new CreatePrivateConversationRequest(student2Id);

        mockMvc.perform(post("/api/conversations/private")
                        .header("Authorization", "Bearer " + student1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").exists())
                .andExpect(jsonPath("$.type").value("PRIVATE"))
                .andExpect(jsonPath("$.participants").isArray());
    }

    @Test
    void testGetOrCreateGroupConversation_Success() throws Exception {
        mockMvc.perform(post("/api/conversations/group/" + groupId)
                        .header("Authorization", "Bearer " + student1Token))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").exists())
                .andExpect(jsonPath("$.type").value("GROUP"))
                .andExpect(jsonPath("$.hostelGroupId").value(groupId));
    }

    @Test
    void testSendMessageAndGetMessages_Success() throws Exception {
        // Create conversation
        CreatePrivateConversationRequest createReq = new CreatePrivateConversationRequest(student2Id);
        MvcResult convResult = mockMvc.perform(post("/api/conversations/private")
                        .header("Authorization", "Bearer " + student1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createReq)))
                .andExpect(status().isCreated())
                .andReturn();

        long convId = objectMapper.readTree(convResult.getResponse().getContentAsString()).get("id").asLong();

        // Send message
        SendMessageRequest msgReq = new SendMessageRequest("Hello from controller test!");
        mockMvc.perform(post("/api/conversations/" + convId + "/messages")
                        .header("Authorization", "Bearer " + student1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(msgReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").exists())
                .andExpect(jsonPath("$.content").value("Hello from controller test!"))
                .andExpect(jsonPath("$.senderEmail").value("s1@example.com"));

        // Get messages
        mockMvc.perform(get("/api/conversations/" + convId + "/messages")
                        .header("Authorization", "Bearer " + student2Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$[0].content").value("Hello from controller test!"));

        // Mark as read
        mockMvc.perform(patch("/api/conversations/" + convId + "/read")
                        .header("Authorization", "Bearer " + student2Token))
                .andExpect(status().isOk());
    }

    @Test
    void testSendMessage_EmptyContent_Returns400BadRequest() throws Exception {
        CreatePrivateConversationRequest createReq = new CreatePrivateConversationRequest(student2Id);
        MvcResult convResult = mockMvc.perform(post("/api/conversations/private")
                        .header("Authorization", "Bearer " + student1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createReq)))
                .andExpect(status().isCreated())
                .andReturn();

        long convId = objectMapper.readTree(convResult.getResponse().getContentAsString()).get("id").asLong();

        // Empty string
        SendMessageRequest emptyReq = new SendMessageRequest("");
        mockMvc.perform(post("/api/conversations/" + convId + "/messages")
                        .header("Authorization", "Bearer " + student1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(emptyReq)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        // Whitespace only string
        SendMessageRequest blankReq = new SendMessageRequest("   ");
        mockMvc.perform(post("/api/conversations/" + convId + "/messages")
                        .header("Authorization", "Bearer " + student1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(blankReq)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    void testFormerGroupMember_CannotAccessGroupConversation_Returns403() throws Exception {
        // 1. Student 1 is a member and accesses/creates group conversation
        MvcResult convResult = mockMvc.perform(post("/api/conversations/group/" + groupId)
                        .header("Authorization", "Bearer " + student1Token))
                .andExpect(status().isCreated())
                .andReturn();

        long convId = objectMapper.readTree(convResult.getResponse().getContentAsString()).get("id").asLong();

        // 2. Remove student 1 from the hostel group
        membershipService.removeUserFromGroup(groupId, student1Id);

        // 3. Attempting to get conversation details should return 403 Forbidden
        mockMvc.perform(get("/api/conversations/" + convId)
                        .header("Authorization", "Bearer " + student1Token))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));

        // 4. Attempting to send a message should return 403 Forbidden
        SendMessageRequest msgReq = new SendMessageRequest("Attempt after leaving group");
        mockMvc.perform(post("/api/conversations/" + convId + "/messages")
                        .header("Authorization", "Bearer " + student1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(msgReq)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));

        // 5. Attempting to retrieve messages should return 403 Forbidden
        mockMvc.perform(get("/api/conversations/" + convId + "/messages")
                        .header("Authorization", "Bearer " + student1Token))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));

        // 6. Attempting to mark as read should return 403 Forbidden
        mockMvc.perform(patch("/api/conversations/" + convId + "/read")
                        .header("Authorization", "Bearer " + student1Token))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
    }

    @Test
    void testUnauthenticated_Returns401() throws Exception {
        mockMvc.perform(get("/api/conversations"))
                .andExpect(status().isUnauthorized());
    }
}
