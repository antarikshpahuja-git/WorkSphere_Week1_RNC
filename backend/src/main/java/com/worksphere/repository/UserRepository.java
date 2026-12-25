package com.worksphere.repository;

import com.worksphere.entity.RoleName;
import com.worksphere.entity.UserEntity;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<UserEntity, Long> {

    Optional<UserEntity> findByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCase(String email);

    long countByRole_Name(RoleName roleName);

    List<UserEntity> findAllByOrderByIdAsc();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT u FROM UserEntity u JOIN FETCH u.role WHERE u.id = :id")
    Optional<UserEntity> findByIdForUpdate(@Param("id") Long id);

    /**
     * Locks all active users holding the given role in deterministic ID order
     * so concurrent role-demotion or deactivation requests cannot leave zero active ADMINs.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT u FROM UserEntity u JOIN FETCH u.role r WHERE r.name = :roleName AND u.active = true ORDER BY u.id ASC")
    List<UserEntity> findActiveByRoleForUpdate(@Param("roleName") RoleName roleName);
}
