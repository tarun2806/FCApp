package com.farmers2customers.store.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.farmers2customers.store.entity.StoreSetting;

public interface StoreSettingRepository extends JpaRepository<StoreSetting, Long> {

    Optional<StoreSetting> findByStoreIdAndSettingKey(Long storeId, String settingKey);

    Optional<StoreSetting> findByStoreIdIsNullAndSettingKey(String settingKey);

    List<StoreSetting> findByStoreId(Long storeId);

    List<StoreSetting> findByStoreIdIsNull();
}
