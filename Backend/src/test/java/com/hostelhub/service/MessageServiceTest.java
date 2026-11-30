package com.hostelhub.service;

import com.hostelhub.dto.*;
import com.hostelhub.exception.UnauthorizedConversationAccessException;
import com.hostelhub.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class MessageServiceTest {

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
    private ConversationResponse conversation;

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

        conversation = conversationService.createOrGetPrivateConversation(student2.getId(), student1.getEmail());
    }

    @Test
    void testSendMessage_Success() {
        SendMessageRequest request = new SendMessageRequest("Can you share notes for today?");
        MessageResponse response = messageService.sendMessage(conversation.getId(), request, student1.getEmail());

        assertNotNull(response.getId());
        assertEquals(conversation.getId(), response.getConversationId());
        assertEquals(student1.getId(), response.getSenderId());
        assertEquals("Student One", response.getSenderName());
        assertEquals("Can you share notes for today?", response.getContent());
        assertNotNull(response.getCreatedAt());
    }

    @Test
    void testSendMessage_UnauthorizedUser_ThrowsException() {
        SendMessageRequest request = new SendMessageRequest("Unauthorized message");
        assertThrows(UnauthorizedConversationAccessException.class, () ->
                messageService.sendMessage(conversation.getId(), request, student3.getEmail()));
    }

    @Test
    void testGetMessages_OrderedChronologically() {
        messageService.sendMessage(conversation.getId(), new SendMessageRequest("Message 1"), student1.getEmail());
        messageService.sendMessage(conversation.getId(), new SendMessageRequest("Message 2"), student2.getEmail());

        List<MessageResponse> messages = messageService.getMessages(conversation.getId(), student1.getEmail());
        assertEquals(2, messages.size());
        assertEquals("Message 1", messages.get(0).getContent());
        assertEquals("Message 2", messages.get(1).getContent());
    }

    @Test
    void testMarkConversationAsRead_Success() {
        messageService.sendMessage(conversation.getId(), new SendMessageRequest("Unread message"), student2.getEmail());

        // Student 1 marks read
        assertDoesNotThrow(() -> messageService.markConversationAsRead(conversation.getId(), student1.getEmail()));

        // Check messages list for student 1
        List<MessageResponse> messages = messageService.getMessages(conversation.getId(), student1.getEmail());
        assertEquals(1, messages.size());
        assertTrue(messages.get(0).isRead());
    }

    @Test
    void testGroupConversation_FormerMember_CannotSendOrGetMessages() {
        GroupResponse group = groupService.createGroup(new CreateGroupRequest("Block C", "Block C Hostel", "BLK-C"));
        membershipService.addUserToGroup(group.getId(), student1.getId());

        ConversationResponse groupConv = conversationService.getOrCreateGroupConversation(group.getId(), student1.getEmail());

        // Student 1 sends a message while a member
        messageService.sendMessage(groupConv.getId(), new SendMessageRequest("Hello Block C"), student1.getEmail());

        // Remove student 1 from the group
        membershipService.removeUserFromGroup(group.getId(), student1.getId());

        // Sending message should fail with UnauthorizedConversationAccessException
        assertThrows(UnauthorizedConversationAccessException.class, () ->
                messageService.sendMessage(groupConv.getId(), new SendMessageRequest("New message after removal"), student1.getEmail()));

        // Getting messages should fail with UnauthorizedConversationAccessException
        assertThrows(UnauthorizedConversationAccessException.class, () ->
                messageService.getMessages(groupConv.getId(), student1.getEmail()));

        // Marking as read should fail with UnauthorizedConversationAccessException
        assertThrows(UnauthorizedConversationAccessException.class, () ->
                messageService.markConversationAsRead(groupConv.getId(), student1.getEmail()));
    }
}
