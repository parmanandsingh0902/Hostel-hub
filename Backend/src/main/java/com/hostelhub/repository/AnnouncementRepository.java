package com.hostelhub.repository;

import com.hostelhub.model.Announcement;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface AnnouncementRepository extends JpaRepository<Announcement, Long> {

    List<Announcement> findByHostelGroupIdOrderByCreatedAtDesc(Long hostelGroupId);

    void deleteByHostelGroupId(Long hostelGroupId);
}
