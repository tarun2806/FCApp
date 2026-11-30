package com.farmers2customers.store.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.farmers2customers.store.entity.BrandSetting;

public interface BrandSettingRepository extends JpaRepository<BrandSetting, Long> {

    Optional<BrandSetting> findBySettingKey(String settingKey);
}
