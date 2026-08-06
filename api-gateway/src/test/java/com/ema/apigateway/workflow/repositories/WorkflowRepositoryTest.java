package com.ema.apigateway.workflow.repositories;

import com.ema.apigateway.workflow.entities.Workflow;
import com.ema.apigateway.workflow.repositories.interfaces.WorkflowRepository;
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
class WorkflowRepositoryTest {

    @Autowired
    private WorkflowRepository workflowRepository;

    private Workflow newWorkflow(UUID userId, String name, Instant createdAt) {
        try {
            Constructor<Workflow> c = Workflow.class.getDeclaredConstructor();
            c.setAccessible(true);
            Workflow w = c.newInstance();
            setField(w, "userId", userId);
            setField(w, "createdAt", createdAt);
            w.setName(name);
            w.setVersion(1);
            return w;
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private void setField(Object target, String fieldName, Object value) throws Exception {
        Field f = target.getClass().getDeclaredField(fieldName);
        f.setAccessible(true);
        f.set(target, value);
    }

    @Test
    void create_workflow_should_persist_and_assign_id() {
        Workflow w = newWorkflow(UUID.randomUUID(), "my workflow", Instant.now());
        Workflow saved = workflowRepository.save(w);
        assertThat(saved.getId()).isNotNull();
        Optional<Workflow> found = workflowRepository.findById(saved.getId());
        assertThat(found).isPresent();
        assertThat(found.get().getName()).isEqualTo("my workflow");
    }

    @Test
    void get_workflow_by_id_should_return_workflow() {
        Workflow w = newWorkflow(UUID.randomUUID(), "getme", Instant.now());
        Workflow saved = workflowRepository.save(w);
        Optional<Workflow> found = workflowRepository.findById(saved.getId());
        assertThat(found).isPresent();
        assertThat(found.get().getName()).isEqualTo("getme");
    }

    @Test
    void update_workflow_should_change_name_and_version() {
        Workflow w = newWorkflow(UUID.randomUUID(), "old", Instant.now());
        Workflow saved = workflowRepository.save(w);

        saved.setName("newname");
        saved.setVersion(2);
        workflowRepository.saveAndFlush(saved);

        Workflow updated = workflowRepository.findById(saved.getId()).orElseThrow();
        assertThat(updated.getName()).isEqualTo("newname");
        assertThat(updated.getVersion()).isEqualTo(2);
    }

    @Test
    void delete_workflow_should_remove_workflow() {
        Workflow w = newWorkflow(UUID.randomUUID(), "del", Instant.now());
        Workflow saved = workflowRepository.save(w);
        UUID id = saved.getId();

        workflowRepository.deleteById(id);
        assertThat(workflowRepository.findById(id)).isEmpty();
    }

    @Test
    void create_workflow_with_null_name_should_throw_data_integrity_violation() {
        Workflow w = newWorkflow(UUID.randomUUID(), null, Instant.now());
        assertThrows(DataIntegrityViolationException.class, () -> workflowRepository.saveAndFlush(w));
    }

    @Test
    void find_by_id_should_return_empty_for_non_existing_ids() {
        assertThat(workflowRepository.findById(UUID.randomUUID())).isEmpty();
    }

    @Test
    void create_workflow_with_null_created_at_should_throw_data_integrity_violation() {
        Workflow w = newWorkflow(UUID.randomUUID(), "nodatetime", null);
        assertThrows(DataIntegrityViolationException.class, () -> workflowRepository.saveAndFlush(w));
    }
}
