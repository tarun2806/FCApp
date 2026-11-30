package com.farmers2customers.store.repository;

import java.time.LocalDate;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.farmers2customers.store.entity.StoreHoliday;

public interface StoreHolidayRepository extends JpaRepository<StoreHoliday, Long> {

    List<StoreHoliday> findByStoreId(Long storeId);

    void deleteByStoreId(Long storeId);

    boolean existsByStoreIdAndHolidayDate(Long storeId, LocalDate holidayDate);
}
