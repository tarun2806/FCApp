package com.farmers2customers.store.repository;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.farmers2customers.store.entity.StoreServiceArea;

public interface StoreServiceAreaRepository extends JpaRepository<StoreServiceArea, Long> {
    List<StoreServiceArea> findByStoreIdAndActiveTrue(Long storeId);
    List<StoreServiceArea> findByStoreId(Long storeId);
    List<StoreServiceArea> findByStoreIdAndPincode(Long storeId, String pincode);
    Optional<StoreServiceArea> findByIdAndStoreId(Long id, Long storeId);

    /**
     * Spatial coverage: ids of active service-area polygons containing the
     * given WGS84 point, evaluated inside MySQL (no JVM point-in-polygon).
     * Areas without a populated polygon hold GEOMETRYCOLLECTION EMPTY
     * (ST_IsEmpty) and never match — callers fall back to the store's
     * delivery_radius_km / pincode rules as before.
     *
     * MySQL 8 axis-order quirk: ST_GeomFromText WKT for SRID 4326 is parsed
     * in latitude-longitude order, but POINT(x, y) keeps x = longitude.
     * POINT(:lng, :lat) is therefore correct here; any polygon WKT written
     * into this column must use lat-first ordinate order to match.
     */
    @Query(value = """
            SELECT ssa.store_id
            FROM store_service_areas ssa
            WHERE ssa.is_active = 1
              AND NOT ST_IsEmpty(ssa.polygon)
              AND ST_Contains(ssa.polygon, ST_SRID(POINT(:lng, :lat), 4326))
            """, nativeQuery = true)
    List<Long> findStoreIdsCoveringPoint(@Param("lat") BigDecimal lat, @Param("lng") BigDecimal lng);

    /** Same spatial check scoped to one outlet. */
    @Query(value = """
            SELECT COUNT(*)
            FROM store_service_areas ssa
            WHERE ssa.store_id = :storeId
              AND ssa.is_active = 1
              AND NOT ST_IsEmpty(ssa.polygon)
              AND ST_Contains(ssa.polygon, ST_SRID(POINT(:lng, :lat), 4326))
            """, nativeQuery = true)
    long countCoveringForStore(@Param("storeId") Long storeId,
                               @Param("lat") BigDecimal lat,
                               @Param("lng") BigDecimal lng);
}
