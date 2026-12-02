package com.olp.repository;

import com.olp.entity.PlatformAnnouncement;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface PlatformAnnouncementRepository extends JpaRepository<PlatformAnnouncement, Integer> {

    List<PlatformAnnouncement> findAllByOrderByCreatedAtDesc();
}
