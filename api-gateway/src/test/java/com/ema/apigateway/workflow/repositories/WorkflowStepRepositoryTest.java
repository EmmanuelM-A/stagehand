package com.ema.apigateway.workflow.repositories;

import com.ema.apigateway.workflow.entities.WorkflowStep;
import com.ema.apigateway.workflow.repositories.interfaces.WorkflowStepRepository;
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
class WorkflowStepRepositoryTest {

    @Autowired
    private WorkflowStepRepository workflowStepRepository;

    private WorkflowStep newStep(UUID workflowId, int order, String stepType, String config) {
        try {
            Constructor<WorkflowStep> c = WorkflowStep.class.getDeclaredConstructor();
            c.setAccessible(true);
            WorkflowStep s = c.newInstance();
            setField(s, "workflowId", workflowId);
            s.setStepOrder(order);
            setField(s, "stepType", stepType);
            s.setConfig(config);
            return s;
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
    void create_step_should_persist_and_assign_id() {
        WorkflowStep s = newStep(UUID.randomUUID(), 1, "TYPE", "{}");
        WorkflowStep saved = workflowStepRepository.save(s);
        assertThat(saved.getId()).isNotNull();
        Optional<WorkflowStep> found = workflowStepRepository.findById(saved.getId());
        assertThat(found).isPresent();
        assertThat(found.get().getStepOrder()).isEqualTo(1);
    }

    @Test
    void get_step_by_id_should_return_step() {
        WorkflowStep s = newStep(UUID.randomUUID(), 2, "T2", "{\"k\":\"v\"}");
        WorkflowStep saved = workflowStepRepository.save(s);
        Optional<WorkflowStep> found = workflowStepRepository.findById(saved.getId());
        assertThat(found).isPresent();
        assertThat(found.get().getStepOrder()).isEqualTo(2);
    }

    @Test
    void update_step_should_change_order_and_config() {
        WorkflowStep s = newStep(UUID.randomUUID(), 3, "T3", "{}");
        WorkflowStep saved = workflowStepRepository.save(s);

        saved.setStepOrder(5);
        saved.setConfig("{\"changed\":true}");
        workflowStepRepository.saveAndFlush(saved);

        WorkflowStep updated = workflowStepRepository.findById(saved.getId()).orElseThrow();
        assertThat(updated.getStepOrder()).isEqualTo(5);
        assertThat(updated.getConfig()).isEqualTo("{\"changed\":true}");
    }

    @Test
    void delete_step_should_remove_step() {
        WorkflowStep s = newStep(UUID.randomUUID(), 4, "T4", "{}");
        WorkflowStep saved = workflowStepRepository.save(s);
        UUID id = saved.getId();

        workflowStepRepository.deleteById(id);
        assertThat(workflowStepRepository.findById(id)).isEmpty();
    }

    @Test
    void create_step_with_null_step_type_should_throw_data_integrity_violation() {
        WorkflowStep s = newStep(UUID.randomUUID(), 1, null, "{}");
        assertThrows(DataIntegrityViolationException.class, () -> workflowStepRepository.saveAndFlush(s));
    }

    @Test
    void find_by_id_should_return_empty_for_non_existing_ids() {
        assertThat(workflowStepRepository.findById(UUID.randomUUID())).isEmpty();
    }

    @Test
    void create_step_with_null_workflow_id_should_throw_data_integrity_violation() {
        WorkflowStep s = newStep(null, 1, "T", "{}");
        assertThrows(DataIntegrityViolationException.class, () -> workflowStepRepository.saveAndFlush(s));
    }
}
