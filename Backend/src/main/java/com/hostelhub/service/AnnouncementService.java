package com.hostelhub.service;

import com.hostelhub.dto.AnnouncementResponse;
import com.hostelhub.dto.CreateAnnouncementRequest;
import com.hostelhub.event.AnnouncementCreatedEvent;
import com.hostelhub.exception.AnnouncementNotFoundException;
import com.hostelhub.exception.GroupNotFoundException;
import com.hostelhub.exception.UserNotFoundException;
import com.hostelhub.model.*;
import com.hostelhub.repository.AnnouncementRepository;
import com.hostelhub.repository.GroupMembershipRepository;
import com.hostelhub.repository.HostelGroupRepository;
import com.hostelhub.repository.UserRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.stream.Collectors;

@Service
@Transactional
public class AnnouncementService {

    private final AnnouncementRepository announcementRepository;
    private final HostelGroupRepository groupRepository;
    private final UserRepository userRepository;
    private final GroupMembershipRepository membershipRepository;
    private final ApplicationEventPublisher eventPublisher;

    public AnnouncementService(AnnouncementRepository announcementRepository,
                               HostelGroupRepository groupRepository,
                               UserRepository userRepository,
                               GroupMembershipRepository membershipRepository,
                               ApplicationEventPublisher eventPublisher) {
        this.announcementRepository = announcementRepository;
        this.groupRepository = groupRepository;
        this.userRepository = userRepository;
        this.membershipRepository = membershipRepository;
        this.eventPublisher = eventPublisher;
    }

    public AnnouncementResponse createAnnouncement(Long groupId, CreateAnnouncementRequest request, String currentUserEmail) {
        User currentUser = getUserByEmail(currentUserEmail);

        if (currentUser.getRole() != Role.WARDEN && currentUser.getRole() != Role.ADMIN) {
            throw new AccessDeniedException("Only Wardens and Admins can publish announcements");
        }

        HostelGroup group = groupRepository.findById(groupId)
                .orElseThrow(() -> new GroupNotFoundException("Hostel group not found with ID: " + groupId));

        // Wardens can only publish announcements for groups they are assigned to
        if (currentUser.getRole() == Role.WARDEN) {
            boolean isAssignedToGroup = membershipRepository.existsByUserIdAndGroupId(currentUser.getId(), groupId);
            if (!isAssignedToGroup) {
                throw new AccessDeniedException("Wardens can only publish announcements for their assigned hostel groups");
            }
        }

        Announcement announcement = new Announcement();
        announcement.setTitle(request.getTitle());
        announcement.setContent(request.getContent());
        announcement.setPriority(request.getPriority() != null ? request.getPriority() : AnnouncementPriority.NORMAL);
        announcement.setHostelGroup(group);
        announcement.setAuthor(currentUser);

        Announcement saved = announcementRepository.save(announcement);
        AnnouncementResponse response = mapToResponse(saved);
        eventPublisher.publishEvent(new AnnouncementCreatedEvent(groupId, response));
        return response;
    }

    @Transactional(readOnly = true)
    public List<AnnouncementResponse> getAnnouncementsByGroup(Long groupId, String currentUserEmail) {
        User currentUser = getUserByEmail(currentUserEmail);

        if (!groupRepository.existsById(groupId)) {
            throw new GroupNotFoundException("Hostel group not found with ID: " + groupId);
        }

        if (currentUser.getRole() == Role.STUDENT) {
            boolean isMember = membershipRepository.existsByUserIdAndGroupId(currentUser.getId(), groupId);
            if (!isMember) {
                throw new AccessDeniedException("Students can only view announcements for their own hostel group");
            }
        }

        return announcementRepository.findByHostelGroupIdOrderByCreatedAtDesc(groupId).stream()
                .map(this::mapToResponse)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public AnnouncementResponse getAnnouncementById(Long id, String currentUserEmail) {
        User currentUser = getUserByEmail(currentUserEmail);
        Announcement announcement = announcementRepository.findById(id)
                .orElseThrow(() -> new AnnouncementNotFoundException("Announcement not found with ID: " + id));

        if (currentUser.getRole() == Role.STUDENT) {
            boolean isMember = membershipRepository.existsByUserIdAndGroupId(currentUser.getId(), announcement.getHostelGroup().getId());
            if (!isMember) {
                throw new AccessDeniedException("Students can only view announcements for their own hostel group");
            }
        }

        return mapToResponse(announcement);
    }

    public void deleteAnnouncement(Long id, String currentUserEmail) {
        User currentUser = getUserByEmail(currentUserEmail);
        Announcement announcement = announcementRepository.findById(id)
                .orElseThrow(() -> new AnnouncementNotFoundException("Announcement not found with ID: " + id));

        if (currentUser.getRole() != Role.WARDEN && currentUser.getRole() != Role.ADMIN) {
            throw new AccessDeniedException("Only Wardens and Admins can delete announcements");
        }

        // If Warden, verify the warden authored this announcement (Admins can delete any)
        if (currentUser.getRole() == Role.WARDEN && !announcement.getAuthor().getId().equals(currentUser.getId())) {
            throw new AccessDeniedException("Wardens can only delete their own announcements");
        }

        announcementRepository.deleteById(id);
    }

    private User getUserByEmail(String email) {
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new UserNotFoundException("User not found with email: " + email));
    }

    private AnnouncementResponse mapToResponse(Announcement announcement) {
        return new AnnouncementResponse(
                announcement.getId(),
                announcement.getTitle(),
                announcement.getContent(),
                announcement.getPriority(),
                announcement.getHostelGroup().getId(),
                announcement.getHostelGroup().getName(),
                announcement.getAuthor().getId(),
                announcement.getAuthor().getName(),
                announcement.getAuthor().getRole().name(),
                announcement.getCreatedAt(),
                announcement.getUpdatedAt()
        );
    }
}
