package com.daymate.backend.tasks;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface TaskRepository extends JpaRepository<Task, Long> {

    List<Task> findAllByUserIdOrderByDueDateAscDueTimeAscIdAsc(UUID userId);

    List<Task> findAllByUserIdAndDueDateBetweenOrderByDueDateAscDueTimeAscIdAsc(
            UUID userId,
            LocalDate from,
            LocalDate to);

    Optional<Task> findByIdAndUserId(Long id, UUID userId);

    List<Task> findAllByOrderByDueDateDescIdDesc();

    long countByCompletedTrue();

    long countByCompletedFalseAndDueDateBefore(LocalDate dueDate);

    void deleteAllByUserId(UUID userId);
}
