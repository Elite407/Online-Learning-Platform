package com.olp.repository;

import com.olp.entity.PlatformSetting;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface PlatformSettingRepository extends JpaRepository<PlatformSetting, Integer> {

    Optional<PlatformSetting> findBySettingKey(String settingKey);

    List<PlatformSetting> findByCategoryOrderBySettingKeyAsc(String category);
}
