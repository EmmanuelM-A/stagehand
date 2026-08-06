package com.ema.apigateway.execution.repositories;

import com.ema.apigateway.execution.entities.WorkflowExecution;
import com.ema.apigateway.execution.repositories.interfaces.WorkflowExecutionRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.annotation.Transactional;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

@SpringBootTest
@Transactional
@TestPropertySource(properties = {
        "spring.flyway.enabled=false",
        "spring.datasource.url=jdbc:h2:mem:testdb;DB_CLOSE_DELAY=-1",
        "spring.datasource.driverClassName=org.h2.Driver",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
class WorkflowExecutionRepositoryTest {

    @Autowired
    private WorkflowExecutionRepository workflowExecutionRepository;

    private WorkflowExecution newExecution(UUID workflowId, String status, Instant startedAt) {
        try {
            Constructor<WorkflowExecution> c = WorkflowExecution.class.getDeclaredConstructor();
            c.setAccessible(true);
            WorkflowExecution e = c.newInstance();
            setField(e, "workflowId", workflowId);
            e.setStatus(status);
            setField(e, "startedAt", startedAt);
            return e;
        } catch (Exception ex) {
            throw new RuntimeException(ex);
        }
    }

    private void setField(Object target, String fieldName, Object value) throws Exception {
        Field f = target.getClass().getDeclaredField(fieldName);
        f.setAccessible(true);
        f.set(target, value);
    }

    @Test
    void create_execution_should_persist_and_assign_id() {
        WorkflowExecution e = newExecution(UUID.randomUUID(), "RUNNING", Instant.now());
        WorkflowExecution saved = workflowExecutionRepository.save(e);
        assertThat(saved.getId()).isNotNull();
        Optional<WorkflowExecution> found = workflowExecutionRepository.findById(saved.getId());
        assertThat(found).isPresent();
        assertThat(found.get().getStatus()).isEqualTo("RUNNING");
    }

    @Test
    void get_execution_by_id_should_return_execution() {
        WorkflowExecution e = newExecution(UUID.randomUUID(), "DONE", Instant.now());
        WorkflowExecution saved = workflowExecutionRepository.save(e);
        Optional<WorkflowExecution> found = workflowExecutionRepository.findById(saved.getId());
        assertThat(found).isPresent();
        assertThat(found.get().getStatus()).isEqualTo("DONE");
    }

    @Test
    void update_execution_should_set_finished_at_and_status() {
        WorkflowExecution e = newExecution(UUID.randomUUID(), "RUNNING", Instant.now());
        WorkflowExecution saved = workflowExecutionRepository.save(e);

        saved.setStatus("FINISHED");
        saved.setFinishedAt(Instant.now());
        workflowExecutionRepository.saveAndFlush(saved);

        WorkflowExecution updated = workflowExecutionRepository.findById(saved.getId()).orElseThrow();
        assertThat(updated.getStatus()).isEqualTo("FINISHED");
        assertThat(updated.getFinishedAt()).isNotNull();
    }

    @Test
    void delete_execution_should_remove() {
        WorkflowExecution e = newExecution(UUID.randomUUID(), "RUNNING", Instant.now());
        WorkflowExecution saved = workflowExecutionRepository.save(e);
        UUID id = saved.getId();

        workflowExecutionRepository.deleteById(id);
        assertThat(workflowExecutionRepository.findById(id)).isEmpty();
    }

    @Test
    void create_execution_with_null_workflow_id_should_throw_data_integrity_violation() {
        WorkflowExecution e = newExecution(null, "RUNNING", Instant.now());
        assertThrows(DataIntegrityViolationException.class, () -> workflowExecutionRepository.saveAndFlush(e));
    }

    @Test
    void find_by_id_should_return_empty_for_non_existing_ids() {
        assertThat(workflowExecutionRepository.findById(UUID.randomUUID())).isEmpty();
    }

    @Test
    void create_execution_with_null_started_at_should_throw_data_integrity_violation() {
        WorkflowExecution e = newExecution(UUID.randomUUID(), "RUNNING", null);
        assertThrows(DataIntegrityViolationException.class, () -> workflowExecutionRepository.saveAndFlush(e));
    }
}
