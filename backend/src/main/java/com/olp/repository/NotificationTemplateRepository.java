package com.olp.repository;

import com.olp.entity.NotificationTemplate;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface NotificationTemplateRepository extends JpaRepository<NotificationTemplate, Integer> {

    Optional<NotificationTemplate> findByTemplateKey(String templateKey);

    List<NotificationTemplate> findAllByOrderByTemplateKeyAsc();
}
