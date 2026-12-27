package com.worksphere.repository;

import com.worksphere.entity.TeamEntity;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface TeamRepository extends JpaRepository<TeamEntity, Long> {

    Optional<TeamEntity> findByNameIgnoreCase(String name);

    boolean existsByNameIgnoreCase(String name);

    List<TeamEntity> findAllByManager_Id(Long managerId);

    boolean existsByIdAndManager_Id(Long teamId, Long managerId);

    @Query("SELECT t FROM TeamEntity t LEFT JOIN FETCH t.manager ORDER BY t.id ASC")
    List<TeamEntity> findAllWithManagerOrderByIdAsc();

    @Query("SELECT t FROM TeamEntity t LEFT JOIN FETCH t.manager m WHERE m.id = :managerId ORDER BY t.id ASC")
    List<TeamEntity> findAllByManagerIdWithManager(@Param("managerId") Long managerId);

    @Query("SELECT t FROM TeamEntity t LEFT JOIN FETCH t.manager WHERE t.id = :id")
    Optional<TeamEntity> findByIdWithManager(@Param("id") Long id);

    @Query("SELECT DISTINCT t FROM TeamEntity t " +
            "LEFT JOIN FETCH t.manager " +
            "LEFT JOIN FETCH t.members mem " +
            "LEFT JOIN FETCH mem.role " +
            "WHERE t.id = :id")
    Optional<TeamEntity> findByIdWithMembers(@Param("id") Long id);

    /**
     * Acquires a pessimistic write lock on the team row for safe membership mutations.
     * Callers MUST lock any involved UserEntity row(s) first to preserve global users -> teams lock order.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT t FROM TeamEntity t LEFT JOIN FETCH t.manager WHERE t.id = :id")
    Optional<TeamEntity> findByIdForUpdate(@Param("id") Long id);

    @Query("SELECT CASE WHEN COUNT(m) > 0 THEN true ELSE false END " +
            "FROM TeamEntity t JOIN t.members m " +
            "WHERE t.id = :teamId AND m.id = :userId")
    boolean existsMemberByTeamIdAndUserId(@Param("teamId") Long teamId, @Param("userId") Long userId);

    @Query("SELECT CASE WHEN COUNT(t) > 0 THEN true ELSE false END " +
            "FROM TeamEntity t JOIN t.members m " +
            "WHERE t.manager.id = :managerId AND m.id = :userId")
    boolean existsManagedTeamWithMember(@Param("managerId") Long managerId, @Param("userId") Long userId);

    /**
     * Aggregate member counts in a single query to avoid N+1 lazy collection loads.
     */
    @Query("SELECT t.id, COUNT(m) FROM TeamEntity t LEFT JOIN t.members m WHERE t.id IN :teamIds GROUP BY t.id")
    List<Object[]> countMembersByTeamIds(@Param("teamIds") Collection<Long> teamIds);
}
