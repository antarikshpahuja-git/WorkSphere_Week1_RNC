package com.worksphere.repository;

import com.worksphere.entity.TaskEntity;
import com.worksphere.model.TaskStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface TaskJpaRepository extends JpaRepository<TaskEntity, Long> {

    interface ProjectTaskStatusCount {
        Long getProjectId();
        TaskStatus getStatus();
        long getTaskCount();
    }

    @Query("SELECT tk.project.id AS projectId, tk.status AS status, COUNT(tk) AS taskCount " +
            "FROM TaskEntity tk " +
            "WHERE tk.project.id IN :projectIds " +
            "GROUP BY tk.project.id, tk.status")
    List<ProjectTaskStatusCount> countTasksByProjectIdsAndStatus(@Param("projectIds") Collection<Long> projectIds);

    List<TaskEntity> findAllByAssignedTo_Id(Long userId);

    List<TaskEntity> findAllByProject_Team_Manager_Id(Long managerId);

    List<TaskEntity> findAllByProject_Id(Long projectId);

    boolean existsByProject_IdAndAssignedTo_Id(Long projectId, Long assignedToId);

    @Query("SELECT CASE WHEN COUNT(tk) > 0 THEN true ELSE false END " +
            "FROM TaskEntity tk " +
            "WHERE tk.project.team.manager.id = :managerId " +
            "AND (tk.assignedTo.id = :userId OR tk.createdBy.id = :userId)")
    boolean existsTaskInManagedTeamInvolvingUser(@Param("managerId") Long managerId, @Param("userId") Long userId);

    @Query("SELECT CASE WHEN COUNT(tk) > 0 THEN true ELSE false END " +
            "FROM TaskEntity tk " +
            "WHERE tk.assignedTo.id = :employeeId AND tk.createdBy.id = :userId")
    boolean existsAssignedTaskCreatedByUser(@Param("employeeId") Long employeeId, @Param("userId") Long userId);

    @Query("SELECT tk.project.team.id FROM TaskEntity tk WHERE tk.id = :id")
    Optional<Long> findTeamIdByTaskId(@Param("id") Long id);

    /**
     * Pure row-level lock without nullable OUTER JOIN FETCH associations
     * so PostgreSQL FOR UPDATE always succeeds safely.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT tk FROM TaskEntity tk WHERE tk.id = :id")
    Optional<TaskEntity> findByIdForUpdate(@Param("id") Long id);

    @Query("SELECT tk FROM TaskEntity tk " +
            "JOIN FETCH tk.project p " +
            "JOIN FETCH p.team t " +
            "LEFT JOIN FETCH t.manager " +
            "LEFT JOIN FETCH tk.assignedTo " +
            "LEFT JOIN FETCH tk.createdBy " +
            "ORDER BY tk.id ASC")
    List<TaskEntity> findAllWithDetailsOrderByIdAsc();

    @Query("SELECT tk FROM TaskEntity tk " +
            "JOIN FETCH tk.project p " +
            "JOIN FETCH p.team t " +
            "LEFT JOIN FETCH t.manager m " +
            "LEFT JOIN FETCH tk.assignedTo " +
            "LEFT JOIN FETCH tk.createdBy " +
            "WHERE m.id = :managerId " +
            "ORDER BY tk.id ASC")
    List<TaskEntity> findAllByManagerIdWithDetails(@Param("managerId") Long managerId);

    @Query("SELECT tk FROM TaskEntity tk " +
            "JOIN FETCH tk.project p " +
            "JOIN FETCH p.team t " +
            "LEFT JOIN FETCH t.manager " +
            "LEFT JOIN FETCH tk.assignedTo a " +
            "LEFT JOIN FETCH tk.createdBy " +
            "WHERE a.id = :userId " +
            "ORDER BY tk.id ASC")
    List<TaskEntity> findAllByAssignedToIdWithDetails(@Param("userId") Long userId);

    @Query("SELECT tk FROM TaskEntity tk " +
            "JOIN FETCH tk.project p " +
            "JOIN FETCH p.team t " +
            "LEFT JOIN FETCH t.manager " +
            "LEFT JOIN FETCH tk.assignedTo " +
            "LEFT JOIN FETCH tk.createdBy " +
            "WHERE tk.id = :id")
    Optional<TaskEntity> findByIdWithDetails(@Param("id") Long id);
}
