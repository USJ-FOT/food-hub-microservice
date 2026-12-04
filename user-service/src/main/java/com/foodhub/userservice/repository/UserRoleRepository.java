package com.foodhub.userservice.repository;

import com.foodhub.userservice.entity.UserRole;
import com.foodhub.userservice.entity.UserRoleId;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface UserRoleRepository extends JpaRepository<UserRole, UserRoleId> {

    @Query("SELECT ur FROM UserRole ur JOIN FETCH ur.role WHERE ur.user.id = :userId")
    List<UserRole> findByUserIdWithRole(@Param("userId") UUID userId);

    boolean existsByIdUserIdAndIdRoleId(UUID userId, UUID roleId);

    void deleteByIdUserIdAndIdRoleId(UUID userId, UUID roleId);
}
