package com.foodhub.menu.repository;

import com.foodhub.menu.entity.MenuItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

@Repository
public interface MenuRepository extends JpaRepository<MenuItem, UUID> {

    List<MenuItem> findByCategoryId(UUID categoryId);

    List<MenuItem> findByNameContainingIgnoreCase(String name);

    List<MenuItem> findByAvailable(Boolean available);

    List<MenuItem> findByPriceGreaterThanEqual(BigDecimal minPrice);

    List<MenuItem> findByPriceLessThanEqual(BigDecimal maxPrice);

    @Query("SELECT m FROM MenuItem m WHERE " +
           "(:minPrice IS NULL OR m.price >= :minPrice) AND " +
           "(:maxPrice IS NULL OR m.price <= :maxPrice)")
    List<MenuItem> findByPriceRange(@Param("minPrice") BigDecimal minPrice, @Param("maxPrice") BigDecimal maxPrice);

    boolean existsByCategoryId(UUID categoryId);
}
