package com.worksphere.repository;

import com.worksphere.model.Task;

import java.util.List;

/**
 * Storage abstraction allowing the Week 1 in-memory store to be replaced
 * with a Spring Data JPA / MySQL repository without modifying TaskService or TaskController.
 */
public interface TaskRepository {

    List<Task> findAll();

    Task save(Task task);
}
