package com.hostelhub.service;

import com.hostelhub.dto.*;
import com.hostelhub.exception.UnauthorizedConversationAccessException;
import com.hostelhub.model.*;
import com.hostelhub.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class ConversationServiceTest {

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
    private ConversationService conversationService;

    @Autowired
    private MessageService messageService;

    @Autowired
    private AuthService authService;

    @Autowired
    private HostelGroupService groupService;

    @Autowired
    private GroupMembershipService membershipService;

    private UserResponse student1;
    private UserResponse student2;
    private UserResponse student3;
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

        student1 = authService.register(new RegisterRequest("Student One", "student1@example.com", "Password123"));
        student2 = authService.register(new RegisterRequest("Student Two", "student2@example.com", "Password123"));
        student3 = authService.register(new RegisterRequest("Student Three", "student3@example.com", "Password123"));

        group = groupService.createGroup(new CreateGroupRequest("Block A", "Boys Hostel Block A", "BLK-A"));
        membershipService.addUserToGroup(group.getId(), student1.getId());
    }

    @Test
    void testCreateOrGetPrivateConversation_Success() {
        ConversationResponse response = conversationService.createOrGetPrivateConversation(student2.getId(), student1.getEmail());

        assertNotNull(response.getId());
        assertEquals(ConversationType.PRIVATE, response.getType());
        assertEquals(2, response.getParticipants().size());
        assertTrue(response.getParticipants().stream().anyMatch(p -> p.getUserId().equals(student1.getId())));
        assertTrue(response.getParticipants().stream().anyMatch(p -> p.getUserId().equals(student2.getId())));
    }

    @Test
    void testCreateOrGetPrivateConversation_Idempotency() {
        ConversationResponse first = conversationService.createOrGetPrivateConversation(student2.getId(), student1.getEmail());
        ConversationResponse second = conversationService.createOrGetPrivateConversation(student1.getId(), student2.getEmail());

        assertEquals(first.getId(), second.getId(), "Subsequent request should return existing conversation rather than duplicating");
    }

    @Test
    void testCreatePrivateConversation_Self_ThrowsException() {
        assertThrows(IllegalArgumentException.class, () ->
                conversationService.createOrGetPrivateConversation(student1.getId(), student1.getEmail()));
    }

    @Test
    void testGetOrCreateGroupConversation_Success() {
        ConversationResponse response = conversationService.getOrCreateGroupConversation(group.getId(), student1.getEmail());

        assertNotNull(response.getId());
        assertEquals(ConversationType.GROUP, response.getType());
        assertEquals(group.getId(), response.getHostelGroupId());
        assertEquals("Block A", response.getHostelGroupName());
    }

    @Test
    void testGetOrCreateGroupConversation_NonMember_ThrowsException() {
        assertThrows(UnauthorizedConversationAccessException.class, () ->
                conversationService.getOrCreateGroupConversation(group.getId(), student2.getEmail()));
    }

    @Test
    void testGetUserConversations_WithUnreadCount() {
        ConversationResponse conv = conversationService.createOrGetPrivateConversation(student2.getId(), student1.getEmail());

        // Student 2 sends a message
        messageService.sendMessage(conv.getId(), new SendMessageRequest("Hello Student One!"), student2.getEmail());

        // Student 1 checks conversations list
        List<ConversationSummaryResponse> summaries = conversationService.getUserConversations(student1.getEmail());
        assertEquals(1, summaries.size());
        assertEquals("Student Two", summaries.get(0).getTitle());
        assertEquals("Hello Student One!", summaries.get(0).getLastMessageContent());
        assertEquals(1, summaries.get(0).getUnreadCount());

        // Student 1 marks conversation read
        messageService.markConversationAsRead(conv.getId(), student1.getEmail());

        // Unread count is now 0
        List<ConversationSummaryResponse> updatedSummaries = conversationService.getUserConversations(student1.getEmail());
        assertEquals(0, updatedSummaries.get(0).getUnreadCount());
    }

    @Test
    void testGetConversationById_UnauthorizedUser_ThrowsException() {
        ConversationResponse conv = conversationService.createOrGetPrivateConversation(student2.getId(), student1.getEmail());

        // Student 3 tries to access private conversation between Student 1 & 2
        assertThrows(UnauthorizedConversationAccessException.class, () ->
                conversationService.getConversationById(conv.getId(), student3.getEmail()));
    }

    @Test
    void testGroupConversation_FormerMember_AccessDeniedAndFilteredFromListing() {
        // 1. Student 1 accesses group conversation and becomes a participant
        ConversationResponse groupConv = conversationService.getOrCreateGroupConversation(group.getId(), student1.getEmail());

        // Verify it shows up in conversation list initially
        List<ConversationSummaryResponse> initialSummaries = conversationService.getUserConversations(student1.getEmail());
        assertTrue(initialSummaries.stream().anyMatch(s -> s.getId().equals(groupConv.getId())));

        // 2. Remove Student 1 from the hostel group
        membershipService.removeUserFromGroup(group.getId(), student1.getId());

        // 3. Getting conversation by ID now throws UnauthorizedConversationAccessException
        assertThrows(UnauthorizedConversationAccessException.class, () ->
                conversationService.getConversationById(groupConv.getId(), student1.getEmail()));

        // 4. Conversation listing for Student 1 no longer includes the group conversation
        List<ConversationSummaryResponse> updatedSummaries = conversationService.getUserConversations(student1.getEmail());
        assertFalse(updatedSummaries.stream().anyMatch(s -> s.getId().equals(groupConv.getId())));
    }
}
