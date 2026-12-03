package com.olp.repository;

import com.olp.entity.AiUserApiKey;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface AiUserApiKeyRepository extends JpaRepository<AiUserApiKey, Integer> {
    Optional<AiUserApiKey> findByUserIdAndProvider(Integer userId, String provider);
    List<AiUserApiKey> findByUserId(Integer userId);
    void deleteByUserIdAndProvider(Integer userId, String provider);
}
