package com.ema.apigateway.integration.execution.repositories;

import com.ema.apigateway.auth.domain.UserRole;
import com.ema.apigateway.auth.entities.User;
import com.ema.apigateway.exceptions.DatabaseException;
import com.ema.apigateway.exceptions.NotFoundException;
import com.ema.apigateway.execution.entities.WorkflowExecution;
import com.ema.apigateway.execution.repositories.WorkflowExecutionRepository;
import com.ema.apigateway.workflow.entities.Workflow;
import com.ema.shared.execution.WorkflowExecutionStatus;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import com.ema.apigateway.support.AbstractPostgresTest;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;

import org.springframework.transaction.annotation.Transactional;

import java.lang.reflect.Field;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

@Transactional
@Tag("integration:db-repo")
class WorkflowExecutionRepositoryTest extends AbstractPostgresTest {

    @Autowired
    private WorkflowExecutionRepository workflowExecutionRepository;

    @PersistenceContext
    private EntityManager entityManager;

    @Test
    void create_should_persist_a_pending_execution_with_an_id_and_start_time() {
        WorkflowExecution created = workflowExecutionRepository.create(new WorkflowExecution(persistWorkflow().getId(), null));

        entityManager.clear();
        WorkflowExecution found = workflowExecutionRepository.findWorkflowExecutionById(created.getId()).orElseThrow();
        assertThat(found.getStatus()).isEqualTo(WorkflowExecutionStatus.PENDING);
        assertThat(found.getStartedAt()).isNotNull();
        assertThat(found.getFinishedAt()).isNull();
    }

    @Test
    void create_should_throw_database_exception_when_the_workflow_id_is_missing() {
        assertThrows(DatabaseException.class, () -> workflowExecutionRepository.create(new WorkflowExecution(null, null)));
    }

    @Test
    void find_workflow_execution_by_id_should_return_empty_for_an_unknown_id() {
        assertThat(workflowExecutionRepository.findWorkflowExecutionById(UUID.randomUUID())).isEmpty();
    }

    @Test
    void update_status_should_set_finished_at_for_a_finished_status() {
        WorkflowExecution execution = persistExecution(persistWorkflow().getId(), WorkflowExecutionStatus.RUNNING, Instant.now());

        workflowExecutionRepository.updateStatus(execution.getId(), WorkflowExecutionStatus.COMPLETED);

        entityManager.clear();
        WorkflowExecution updated = workflowExecutionRepository.findWorkflowExecutionById(execution.getId()).orElseThrow();
        assertThat(updated.getStatus()).isEqualTo(WorkflowExecutionStatus.COMPLETED);
        assertThat(updated.getFinishedAt()).isNotNull();
    }

    @Test
    void update_status_should_clear_finished_at_when_the_execution_runs_again() {
        WorkflowExecution execution = persistExecution(persistWorkflow().getId(), WorkflowExecutionStatus.RUNNING, Instant.now());
        workflowExecutionRepository.updateStatus(execution.getId(), WorkflowExecutionStatus.FAILED);

        workflowExecutionRepository.updateStatus(execution.getId(), WorkflowExecutionStatus.RUNNING);

        entityManager.clear();
        WorkflowExecution updated = workflowExecutionRepository.findWorkflowExecutionById(execution.getId()).orElseThrow();
        assertThat(updated.getStatus()).isEqualTo(WorkflowExecutionStatus.RUNNING);
        assertThat(updated.getFinishedAt()).isNull();
    }

    @Test
    void update_status_should_throw_not_found_for_an_unknown_id() {
        assertThrows(NotFoundException.class, () ->
            workflowExecutionRepository.updateStatus(UUID.randomUUID(), WorkflowExecutionStatus.CANCELLED)
        );
    }

    @Test
    void list_workflow_executions_for_workflow_should_return_only_that_workflows_runs_newest_first() {
        UUID workflowId = persistWorkflow().getId();
        Instant now = Instant.now();
        WorkflowExecution oldest = persistExecution(workflowId, WorkflowExecutionStatus.COMPLETED, now.minus(2, ChronoUnit.HOURS));
        WorkflowExecution newest = persistExecution(workflowId, WorkflowExecutionStatus.RUNNING, now);
        WorkflowExecution middle = persistExecution(workflowId, WorkflowExecutionStatus.FAILED, now.minus(1, ChronoUnit.HOURS));
        persistExecution(persistWorkflow().getId(), WorkflowExecutionStatus.RUNNING, now);

        Page<WorkflowExecution> page = workflowExecutionRepository.listWorkflowExecutionsForWorkflow(
            workflowId, PageRequest.of(0, 10)
        );

        assertThat(page.getContent()).extracting(WorkflowExecution::getId)
            .containsExactly(newest.getId(), middle.getId(), oldest.getId());
        assertThat(page.getTotalElements()).isEqualTo(3);
    }

    @Test
    void list_workflow_executions_for_workflow_should_page_results() {
        UUID workflowId = persistWorkflow().getId();
        Instant now = Instant.now();
        for (int i = 0; i < 3; i++) {
            persistExecution(workflowId, WorkflowExecutionStatus.COMPLETED, now.minus(i, ChronoUnit.MINUTES));
        }

        Page<WorkflowExecution> page = workflowExecutionRepository.listWorkflowExecutionsForWorkflow(
            workflowId, PageRequest.of(1, 2)
        );

        assertThat(page.getContent()).hasSize(1);
        assertThat(page.getTotalElements()).isEqualTo(3);
    }

    /** Persists a workflow and the user who owns it, which runs and steps need for their foreign keys. */
    private Workflow persistWorkflow() {
        User user = new User("user-" + UUID.randomUUID() + "@example.com", "hashed-password", UserRole.USER);
        entityManager.persist(user);
        Workflow workflow = new Workflow(user.getId(), "Workflow");
        entityManager.persist(workflow);
        entityManager.flush();
        return workflow;
    }

    /**
     * Persists an execution with a fixed start time. The entity always starts at "now", so the field is set
     * directly to make the newest-first ordering deterministic.
     */
    private WorkflowExecution persistExecution(UUID workflowId, WorkflowExecutionStatus status, Instant startedAt) {
        WorkflowExecution execution = new WorkflowExecution(workflowId, null);
        execution.setStatus(status);
        setField(execution, "startedAt", startedAt);
        entityManager.persist(execution);
        entityManager.flush();
        return execution;
    }

    private void setField(Object target, String fieldName, Object value) {
        try {
            Field field = target.getClass().getDeclaredField(fieldName);
            field.setAccessible(true);
            field.set(target, value);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }
}
