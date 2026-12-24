package com.worksphere.repository;

import com.worksphere.model.Priority;
import com.worksphere.model.Task;
import com.worksphere.model.TaskStatus;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Thread-safe IN-MEMORY TaskRepository used for Week 1.
 *
 * LIMITATION: Data is NOT persisted to a database. Any tasks created via POST /api/tasks
 * are stored in JVM memory and are lost when the backend application restarts.
 */
@Repository
public class InMemoryTaskRepository implements TaskRepository {

    private final List<Task> tasks = new CopyOnWriteArrayList<>();
    private final AtomicLong idGenerator = new AtomicLong(109);

    public InMemoryTaskRepository() {
        seedInitialTasks();
    }

    @Override
    public List<Task> findAll() {
        return List.copyOf(tasks);
    }

    @Override
    public Task save(Task task) {
        if (task.getId() == null) {
            task.setId(idGenerator.incrementAndGet());
        }
        tasks.add(task);
        return task;
    }

    private void seedInitialTasks() {
        tasks.addAll(List.of(
                new Task(
                        101L,
                        "Add inline validation to login form",
                        "Validate email format, required password length, and display clear inline error messages.",
                        "Aarav Mehta",
                        "Cloud Customer Portal",
                        Priority.HIGH,
                        TaskStatus.TODO,
                        LocalDate.of(2026, 12, 30)
                ),
                new Task(
                        102L,
                        "Draft API contract for task creation",
                        "Document request payload rules, validation errors, and 201 Created response structure.",
                        "Meera Rao",
                        "Cloud Customer Portal",
                        Priority.MEDIUM,
                        TaskStatus.TODO,
                        LocalDate.of(2027, 1, 2)
                ),
                new Task(
                        103L,
                        "Audit mobile table overflow behavior",
                        "Ensure directory and task summary tables scroll horizontally without breaking viewport width.",
                        "Kabir Das",
                        "Unified Design System",
                        Priority.LOW,
                        TaskStatus.TODO,
                        LocalDate.of(2027, 1, 5)
                ),
                new Task(
                        104L,
                        "Build responsive sidebar & top header shell",
                        "Implement collapsible navigation drawer on mobile with active route indicators and role switcher.",
                        "Aarav Mehta",
                        "Cloud Customer Portal",
                        Priority.HIGH,
                        TaskStatus.IN_PROGRESS,
                        LocalDate.of(2026, 12, 28)
                ),
                new Task(
                        105L,
                        "Configure Spring Boot CORS policy",
                        "Allow requests from the local Vite dev server while restricting unexpected origins.",
                        "Meera Rao",
                        "Mobile App v2.4",
                        Priority.MEDIUM,
                        TaskStatus.IN_PROGRESS,
                        LocalDate.of(2026, 12, 29)
                ),
                new Task(
                        106L,
                        "Finalize invoice reconciliation mapping",
                        "Align tax code fields between ERP webhook events and FinOps ledger records.",
                        "Ananya Iyer",
                        "Billing Ledger Sync",
                        Priority.HIGH,
                        TaskStatus.IN_PROGRESS,
                        LocalDate.of(2026, 12, 31)
                ),
                new Task(
                        107L,
                        "Create MySQL ER diagram specification",
                        "Normalize roles, users, teams, projects, tasks, and activity logs with PK/FK constraints.",
                        "Priya Sharma",
                        "Cloud Customer Portal",
                        Priority.LOW,
                        TaskStatus.DONE,
                        LocalDate.of(2026, 12, 23)
                ),
                new Task(
                        108L,
                        "Publish WorkSphere planning document",
                        "Capture problem statement, user stories, functional requirements, and 3-day roadmap.",
                        "Rohan Kapoor",
                        "Executive KPI Digest",
                        Priority.MEDIUM,
                        TaskStatus.DONE,
                        LocalDate.of(2026, 12, 23)
                ),
                new Task(
                        109L,
                        "Define Tailwind color and spacing tokens",
                        "Standardize indigo brand accents, slate surfaces, status badges, and typography scale.",
                        "Kabir Das",
                        "Unified Design System",
                        Priority.LOW,
                        TaskStatus.DONE,
                        LocalDate.of(2026, 12, 24)
                )
        ));
    }
}
