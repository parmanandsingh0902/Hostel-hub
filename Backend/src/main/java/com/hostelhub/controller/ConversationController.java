package com.hostelhub.controller;

import com.hostelhub.dto.*;
import com.hostelhub.service.ConversationService;
import com.hostelhub.service.MessageService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/conversations")
public class ConversationController {

    private final ConversationService conversationService;
    private final MessageService messageService;

    public ConversationController(ConversationService conversationService, MessageService messageService) {
        this.conversationService = conversationService;
        this.messageService = messageService;
    }

    @PostMapping("/private")
    public ResponseEntity<ConversationResponse> createPrivateConversation(
            @Valid @RequestBody CreatePrivateConversationRequest request,
            Authentication authentication) {
        ConversationResponse response = conversationService.createOrGetPrivateConversation(request.getRecipientId(), authentication.getName());
        return new ResponseEntity<>(response, HttpStatus.CREATED);
    }

    @PostMapping("/group/{groupId}")
    public ResponseEntity<ConversationResponse> getOrCreateGroupConversation(
            @PathVariable Long groupId,
            Authentication authentication) {
        ConversationResponse response = conversationService.getOrCreateGroupConversation(groupId, authentication.getName());
        return new ResponseEntity<>(response, HttpStatus.CREATED);
    }

    @GetMapping
    public ResponseEntity<List<ConversationSummaryResponse>> getUserConversations(Authentication authentication) {
        List<ConversationSummaryResponse> conversations = conversationService.getUserConversations(authentication.getName());
        return ResponseEntity.ok(conversations);
    }

    @GetMapping("/{id}")
    public ResponseEntity<ConversationResponse> getConversationById(
            @PathVariable Long id,
            Authentication authentication) {
        ConversationResponse conversation = conversationService.getConversationById(id, authentication.getName());
        return ResponseEntity.ok(conversation);
    }

    @PostMapping("/{conversationId}/messages")
    public ResponseEntity<MessageResponse> sendMessage(
            @PathVariable Long conversationId,
            @Valid @RequestBody SendMessageRequest request,
            Authentication authentication) {
        MessageResponse response = messageService.sendMessage(conversationId, request, authentication.getName());
        return new ResponseEntity<>(response, HttpStatus.CREATED);
    }

    @GetMapping("/{conversationId}/messages")
    public ResponseEntity<List<MessageResponse>> getMessages(
            @PathVariable Long conversationId,
            Authentication authentication) {
        List<MessageResponse> messages = messageService.getMessages(conversationId, authentication.getName());
        return ResponseEntity.ok(messages);
    }

    @PatchMapping("/{conversationId}/read")
    public ResponseEntity<Void> markConversationAsRead(
            @PathVariable Long conversationId,
            Authentication authentication) {
        messageService.markConversationAsRead(conversationId, authentication.getName());
        return ResponseEntity.ok().build();
    }
}
