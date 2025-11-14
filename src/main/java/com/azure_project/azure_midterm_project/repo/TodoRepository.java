package com.azure_project.azure_midterm_project.repo;

import org.springframework.data.jpa.repository.JpaRepository;

import com.azure_project.azure_midterm_project.model.Todo;

public interface TodoRepository extends JpaRepository<Todo, Long> {}
