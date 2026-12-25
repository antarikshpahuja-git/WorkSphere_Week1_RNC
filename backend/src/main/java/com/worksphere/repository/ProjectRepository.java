package com.worksphere.repository;

import com.worksphere.entity.ProjectEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ProjectRepository extends JpaRepository<ProjectEntity, Long> {

    List<ProjectEntity> findAllByTeam_Id(Long teamId);

    List<ProjectEntity> findAllByTeam_Manager_Id(Long managerId);

    Optional<ProjectEntity> findByTeam_IdAndNameIgnoreCase(Long teamId, String name);

    boolean existsByTeam_IdAndNameIgnoreCase(Long teamId, String name);

    @Query("SELECT p FROM ProjectEntity p " +
            "JOIN FETCH p.team t " +
            "LEFT JOIN FETCH t.manager " +
            "ORDER BY p.id ASC")
    List<ProjectEntity> findAllWithTeamOrderByIdAsc();

    @Query("SELECT p FROM ProjectEntity p " +
            "JOIN FETCH p.team t " +
            "LEFT JOIN FETCH t.manager m " +
            "WHERE m.id = :managerId " +
            "ORDER BY p.id ASC")
    List<ProjectEntity> findAllByManagerIdWithTeam(@Param("managerId") Long managerId);

    /**
     * Returns only projects containing at least one task assigned to the given employee.
     * Uses EXISTS to avoid duplicate rows, in-memory filtering, and N+1 lazy loads.
     */
    @Query("SELECT p FROM ProjectEntity p " +
            "JOIN FETCH p.team t " +
            "LEFT JOIN FETCH t.manager " +
            "WHERE EXISTS (" +
            "    SELECT 1 FROM TaskEntity tk " +
            "    WHERE tk.project.id = p.id AND tk.assignedTo.id = :userId" +
            ") " +
            "ORDER BY p.id ASC")
    List<ProjectEntity> findAllByAssignedEmployeeIdWithTeam(@Param("userId") Long userId);

    @Query("SELECT p.team.id FROM ProjectEntity p WHERE p.id = :id")
    Optional<Long> findTeamIdByProjectId(@Param("id") Long id);

    @Query("SELECT p FROM ProjectEntity p " +
            "JOIN FETCH p.team t " +
            "LEFT JOIN FETCH t.manager " +
            "WHERE p.id = :id")
    Optional<ProjectEntity> findByIdWithTeam(@Param("id") Long id);
}
