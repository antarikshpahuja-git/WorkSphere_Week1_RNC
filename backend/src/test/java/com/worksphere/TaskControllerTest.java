package com.worksphere;

import com.worksphere.dto.CreateTaskRequest;
import com.worksphere.dto.TaskResponse;
import com.worksphere.dto.UpdateTaskRequest;
import com.worksphere.dto.UpdateTaskStatusRequest;
import com.worksphere.entity.ProjectEntity;
import com.worksphere.entity.TaskEntity;
import com.worksphere.entity.TeamEntity;
import com.worksphere.model.Priority;
import com.worksphere.model.TaskStatus;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Contract, Bean Validation, null-assignee mapping, and URL security tests
 * compatible with the PostgreSQL/JPA Task API architecture.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class TaskControllerTest {

    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    @Autowired
    private MockMvc mockMvc;

    @Test
    void unauthenticatedRequestsToAllTaskEndpointsReturn401() throws Exception {
        mockMvc.perform(get("/api/tasks")).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.status").value(401));
        mockMvc.perform(get("/api/tasks/1")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/tasks")).andExpect(status().isUnauthorized());
        mockMvc.perform(put("/api/tasks/1")).andExpect(status().isUnauthorized());
        mockMvc.perform(patch("/api/tasks/1/status")).andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/api/tasks/1")).andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(roles = "EMPLOYEE")
    void employeeIsForbiddenFromCreateFullUpdateAndDeleteEndpoints() throws Exception {
        mockMvc.perform(post("/api/tasks")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));

        mockMvc.perform(put("/api/tasks/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));

        mockMvc.perform(delete("/api/tasks/1"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
    }

    @Test
    void createTaskRequestRequiresProjectTitlePriorityStatusAndDueDate() {
        CreateTaskRequest invalid = new CreateTaskRequest(null, null, "   ", null, null, null, null);
        var violations = validator.validate(invalid);
        assertThat(violations)
                .extracting(v -> v.getPropertyPath().toString())
                .containsExactlyInAnyOrder("projectId", "title", "priority", "status", "dueDate");

        CreateTaskRequest validUnassigned = new CreateTaskRequest(
                10L, null, "Valid task", "Optional desc", Priority.HIGH, TaskStatus.TODO, LocalDate.of(2027, 1, 15)
        );
        assertThat(validator.validate(validUnassigned)).isEmpty();
    }

    @Test
    void updateTaskRequestRequiresMandatoryFieldsAndAllowsNullAssignee() {
        UpdateTaskRequest invalid = new UpdateTaskRequest(null, null, "", null, null, null, null);
        var violations = validator.validate(invalid);
        assertThat(violations)
                .extracting(v -> v.getPropertyPath().toString())
                .containsExactlyInAnyOrder("title", "priority", "status", "dueDate");

        UpdateTaskRequest validUnassign = new UpdateTaskRequest(
                10L, null, "Updated task", "Desc", Priority.LOW, TaskStatus.DONE, LocalDate.of(2027, 1, 20)
        );
        assertThat(validator.validate(validUnassign)).isEmpty();
    }

    @Test
    void updateTaskStatusRequestRequiresStatus() {
        assertThat(validator.validate(new UpdateTaskStatusRequest(null))).hasSize(1);
        assertThat(validator.validate(new UpdateTaskStatusRequest(TaskStatus.IN_PROGRESS))).isEmpty();
    }

    @Test
    void taskResponseReturnsNullForBothAssigneeFieldsWhenUnassigned() {
        TeamEntity team = new TeamEntity();
        ReflectionTestUtils.setField(team, "id", 5L);
        team.setName("Core");

        ProjectEntity project = new ProjectEntity();
        ReflectionTestUtils.setField(project, "id", 10L);
        project.setName("Portal");
        project.setTeam(team);

        TaskEntity task = new TaskEntity();
        ReflectionTestUtils.setField(task, "id", 99L);
        task.setTitle("Unassigned");
        task.setDescription("");
        task.setProject(project);
        task.setAssignedTo(null);
        task.setCreatedBy(null);
        task.setPriority(Priority.MEDIUM);
        task.setStatus(TaskStatus.TODO);
        task.setDueDate(LocalDate.of(2027, 2, 1));

        TaskResponse response = TaskResponse.from(task);
        assertThat(response.assignedTo()).isNull();
        assertThat(response.assignedToId()).isNull();
        assertThat(response.projectId()).isEqualTo(10L);
        assertThat(response.teamId()).isEqualTo(5L);
    }
}
