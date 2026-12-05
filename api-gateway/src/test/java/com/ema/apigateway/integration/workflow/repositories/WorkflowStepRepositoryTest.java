package com.ema.apigateway.integration.workflow.repositories;

import com.ema.apigateway.support.AbstractPostgresTest;
import com.ema.apigateway.support.TestUsers;
import com.ema.apigateway.config.settings.RepositorySettings;
import com.ema.apigateway.exceptions.DatabaseException;
import com.ema.shared.execution.StepType;
import com.ema.apigateway.workflow.entities.Workflow;
import com.ema.apigateway.workflow.entities.WorkflowStep;
import com.ema.apigateway.workflow.repositories.WorkflowStepRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.validation.ConstraintViolationException;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static com.ema.apigateway.support.JsonAssertions.assertSameJson;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

@Transactional
@Tag("integration:db-repo")
class WorkflowStepRepositoryTest extends AbstractPostgresTest {

    @Autowired
    private WorkflowStepRepository workflowStepRepository;

    @Autowired
    private RepositorySettings repositorySettings;

    @PersistenceContext
    private EntityManager entityManager;

    private Workflow persistWorkflow() {
        Workflow workflow = new Workflow(TestUsers.persistUser(entityManager), "Parent Workflow");
        entityManager.persist(workflow);
        entityManager.flush();
        return workflow;
    }

    private WorkflowStep buildWorkflowStepEntity(UUID workflowId, int stepOrder, StepType stepType) {
        return new WorkflowStep(workflowId, stepOrder, stepType, "{}");
    }

    private WorkflowStep persistAndFlush(WorkflowStep step) {
        entityManager.persist(step);
        entityManager.flush();
        return step;
    }

    private WorkflowStep loadDetached(UUID id) {
        WorkflowStep found = entityManager.find(WorkflowStep.class, id);
        entityManager.detach(found);
        return found;
    }

    private long countStepsForWorkflow(UUID workflowId) {
        return entityManager.createQuery(
                "SELECT COUNT(step) FROM WorkflowStep step " +
                    "WHERE step.workflowId = :workflowId",
                Long.class
            )
            .setParameter("workflowId", workflowId)
            .getSingleResult();
    }

    private void clearPersistenceContext() {
        entityManager.clear();
    }

    @Test
    void create_many_should_persist_all_steps_and_return_count() {
        Workflow workflow = persistWorkflow();

        List<WorkflowStep> steps = List.of(
            buildWorkflowStepEntity(workflow.getId(), 1, StepType.VALIDATE),
            buildWorkflowStepEntity(workflow.getId(), 2, StepType.TRANSFORM),
            buildWorkflowStepEntity(workflow.getId(), 3, StepType.NOTIFY)
        );

        int created = workflowStepRepository.createMany(steps);

        assertThat(created).isEqualTo(3);

        clearPersistenceContext();
        assertThat(countStepsForWorkflow(workflow.getId())).isEqualTo(3);
    }

    @Test
    void create_many_should_return_zero_for_null_list() {
        assertThat(workflowStepRepository.createMany(null)).isEqualTo(0);
    }

    @Test
    void create_many_should_return_zero_for_empty_list() {
        assertThat(workflowStepRepository.createMany(List.of())).isEqualTo(0);
    }

    @Test
    void create_many_should_persist_all_steps_when_count_is_not_a_multiple_of_batch_size() {
        Workflow workflow = persistWorkflow();
        int batchSize = repositorySettings.bulkInsertionBatchSize();
        int totalSteps = batchSize + 1;

        List<WorkflowStep> steps = new ArrayList<>();
        for (int i = 0; i < totalSteps; i++) {
            steps.add(buildWorkflowStepEntity(workflow.getId(), i, StepType.VALIDATE));
        }

        int created = workflowStepRepository.createMany(steps);
        assertThat(created).isEqualTo(totalSteps);

        clearPersistenceContext();
        assertThat(countStepsForWorkflow(workflow.getId())).isEqualTo(totalSteps);
    }

    @Test
    void create_many_should_throw_database_exception_for_invalid_step_data() {
        List<WorkflowStep> steps = List.of(
            buildWorkflowStepEntity(null, 1, StepType.VALIDATE)
        );

        assertThrows(DatabaseException.class, () -> workflowStepRepository.createMany(steps));
    }

    @Test
    void find_workflow_step_by_id_should_return_step() {
        Workflow workflow = persistWorkflow();
        WorkflowStep step = persistAndFlush(buildWorkflowStepEntity(workflow.getId(), 1, StepType.VALIDATE));

        clearPersistenceContext();

        Optional<WorkflowStep> found = workflowStepRepository.findWorkflowStepById(step.getId());

        assertThat(found).isPresent();
        assertThat(found.get().getWorkflowId()).isEqualTo(workflow.getId());
        assertThat(found.get().getStepType()).isEqualTo(StepType.VALIDATE);
    }

    @Test
    void find_workflow_step_by_id_should_return_empty_for_non_existing_id() {
        Optional<WorkflowStep> found = workflowStepRepository.findWorkflowStepById(UUID.randomUUID());
        assertThat(found).isEmpty();
    }

    @Test
    void find_workflow_step_by_id_should_throw_database_exception_for_null_id() {
        assertThrows(ConstraintViolationException.class, () -> workflowStepRepository.findWorkflowStepById(null));
    }

    @Test
    void list_workflow_steps_for_workflow_should_return_steps_ordered_by_step_order() {
        Workflow workflow = persistWorkflow();
        persistAndFlush(buildWorkflowStepEntity(workflow.getId(), 3, StepType.NOTIFY));
        persistAndFlush(buildWorkflowStepEntity(workflow.getId(), 1, StepType.VALIDATE));
        persistAndFlush(buildWorkflowStepEntity(workflow.getId(), 2, StepType.TRANSFORM));

        clearPersistenceContext();

        Page<WorkflowStep> page = workflowStepRepository.listWorkflowStepsForWorkflow(
            workflow.getId(), PageRequest.of(0, 10)
        );

        assertThat(page.getContent()).extracting(WorkflowStep::getStepOrder)
            .containsExactly(1, 2, 3);
    }

    @Test
    void list_workflow_steps_for_workflow_should_return_correct_page_slice() {
        Workflow workflow = persistWorkflow();
        for (int i = 1; i <= 5; i++) {
            persistAndFlush(buildWorkflowStepEntity(workflow.getId(), i, StepType.VALIDATE));
        }

        clearPersistenceContext();

        Page<WorkflowStep> page0 = workflowStepRepository.listWorkflowStepsForWorkflow(
            workflow.getId(), PageRequest.of(0, 2)
        );
        Page<WorkflowStep> page1 = workflowStepRepository.listWorkflowStepsForWorkflow(
            workflow.getId(), PageRequest.of(1, 2)
        );

        assertThat(page0.getContent()).extracting(WorkflowStep::getStepOrder).containsExactly(1, 2);
        assertThat(page1.getContent()).extracting(WorkflowStep::getStepOrder).containsExactly(3, 4);
    }

    @Test
    void list_workflow_steps_for_workflow_should_return_empty_content_for_workflow_with_no_steps() {
        Workflow workflow = persistWorkflow();

        Page<WorkflowStep> page = workflowStepRepository.listWorkflowStepsForWorkflow(
            workflow.getId(), PageRequest.of(0, 10)
        );

        assertThat(page.getContent()).isEmpty();
    }

    @Test
    void list_workflow_steps_for_workflow_should_only_include_steps_for_that_workflow() {
        Workflow workflowA = persistWorkflow();
        Workflow workflowB = persistWorkflow();

        persistAndFlush(buildWorkflowStepEntity(workflowA.getId(), 1, StepType.VALIDATE));
        persistAndFlush(buildWorkflowStepEntity(workflowA.getId(), 2, StepType.TRANSFORM));
        persistAndFlush(buildWorkflowStepEntity(workflowB.getId(), 1, StepType.VALIDATE));

        clearPersistenceContext();

        Page<WorkflowStep> page = workflowStepRepository.listWorkflowStepsForWorkflow(
            workflowA.getId(), PageRequest.of(0, 10)
        );

        assertThat(page.getContent()).hasSize(2);
        assertThat(page.getContent()).allMatch(step -> step.getWorkflowId().equals(workflowA.getId()));
    }

    @Test
    void list_workflow_steps_for_workflow_should_return_correct_total_element_count() {
        Workflow workflow = persistWorkflow();
        for (int i = 1; i <= 4; i++) {
            persistAndFlush(buildWorkflowStepEntity(workflow.getId(), i, StepType.VALIDATE));
        }

        clearPersistenceContext();

        Page<WorkflowStep> page = workflowStepRepository.listWorkflowStepsForWorkflow(
            workflow.getId(), PageRequest.of(0, 2)
        );

        assertThat(page.getTotalElements()).isEqualTo(4);
    }

    @Test
    void list_workflow_steps_for_workflow_should_return_zero_total_for_workflow_with_no_steps() {
        Workflow workflow = persistWorkflow();

        Page<WorkflowStep> page = workflowStepRepository.listWorkflowStepsForWorkflow(
            workflow.getId(), PageRequest.of(0, 10)
        );

        assertThat(page.getTotalElements()).isEqualTo(0);
    }

    @Test
    void list_all_workflow_steps_for_workflow_should_return_steps_ordered_by_step_order() {
        Workflow workflow = persistWorkflow();
        persistAndFlush(buildWorkflowStepEntity(workflow.getId(), 3, StepType.NOTIFY));
        persistAndFlush(buildWorkflowStepEntity(workflow.getId(), 1, StepType.VALIDATE));
        persistAndFlush(buildWorkflowStepEntity(workflow.getId(), 2, StepType.TRANSFORM));

        clearPersistenceContext();

        List<WorkflowStep> steps = workflowStepRepository.listWorkflowStepsForWorkflow(workflow.getId());

        assertThat(steps).extracting(WorkflowStep::getStepOrder).containsExactly(1, 2, 3);
        assertThat(steps).extracting(WorkflowStep::getStepType)
            .containsExactly(StepType.VALIDATE, StepType.TRANSFORM, StepType.NOTIFY);
    }

    @Test
    void list_all_workflow_steps_for_workflow_should_return_every_step_without_paging() {
        Workflow workflow = persistWorkflow();
        int totalSteps = repositorySettings.bulkInsertionBatchSize() + 1;
        for (int i = 0; i < totalSteps; i++) {
            persistAndFlush(buildWorkflowStepEntity(workflow.getId(), i, StepType.VALIDATE));
        }

        clearPersistenceContext();

        List<WorkflowStep> steps = workflowStepRepository.listWorkflowStepsForWorkflow(workflow.getId());

        assertThat(steps).hasSize(totalSteps);
        assertThat(steps.get(0).getStepOrder()).isEqualTo(0);
        assertThat(steps.get(totalSteps - 1).getStepOrder()).isEqualTo(totalSteps - 1);
    }

    @Test
    void list_all_workflow_steps_for_workflow_should_only_include_steps_for_that_workflow() {
        Workflow workflowA = persistWorkflow();
        Workflow workflowB = persistWorkflow();

        persistAndFlush(buildWorkflowStepEntity(workflowA.getId(), 1, StepType.VALIDATE));
        persistAndFlush(buildWorkflowStepEntity(workflowA.getId(), 2, StepType.TRANSFORM));
        persistAndFlush(buildWorkflowStepEntity(workflowB.getId(), 1, StepType.VALIDATE));

        clearPersistenceContext();

        List<WorkflowStep> steps = workflowStepRepository.listWorkflowStepsForWorkflow(workflowA.getId());

        assertThat(steps).hasSize(2);
        assertThat(steps).allMatch(step -> step.getWorkflowId().equals(workflowA.getId()));
    }

    @Test
    void list_workflow_steps_for_workflow_should_leave_out_archived_steps_with_and_without_paging() {
        Workflow workflow = persistWorkflow();
        WorkflowStep kept = persistAndFlush(buildWorkflowStepEntity(workflow.getId(), 0, StepType.VALIDATE));
        WorkflowStep archived = persistAndFlush(buildWorkflowStepEntity(workflow.getId(), 1, StepType.NOTIFY));
        workflowStepRepository.archiveWorkflowSteps(List.of(archived.getId()), Instant.now());

        clearPersistenceContext();

        assertThat(workflowStepRepository.listWorkflowStepsForWorkflow(workflow.getId()))
            .extracting(WorkflowStep::getId).containsExactly(kept.getId());
        Page<WorkflowStep> page = workflowStepRepository.listWorkflowStepsForWorkflow(workflow.getId(), PageRequest.of(0, 10));
        assertThat(page.getContent()).extracting(WorkflowStep::getId).containsExactly(kept.getId());
        assertThat(page.getTotalElements()).isEqualTo(1);
    }

    @Test
    void archive_workflow_steps_should_set_archived_at_only_on_the_given_steps_and_keep_the_rows() {
        Workflow workflow = persistWorkflow();
        WorkflowStep first = persistAndFlush(buildWorkflowStepEntity(workflow.getId(), 0, StepType.VALIDATE));
        WorkflowStep second = persistAndFlush(buildWorkflowStepEntity(workflow.getId(), 1, StepType.NOTIFY));

        int archived = workflowStepRepository.archiveWorkflowSteps(List.of(second.getId()), Instant.now());

        clearPersistenceContext();

        assertThat(archived).isEqualTo(1);
        assertThat(entityManager.find(WorkflowStep.class, first.getId()).getArchivedAt()).isNull();
        assertThat(entityManager.find(WorkflowStep.class, second.getId()).getArchivedAt()).isNotNull();
        assertThat(countStepsForWorkflow(workflow.getId())).isEqualTo(2);
    }

    @Test
    void workflow_step_exists_should_be_false_when_every_step_is_archived() {
        Workflow workflow = persistWorkflow();
        WorkflowStep step = persistAndFlush(buildWorkflowStepEntity(workflow.getId(), 0, StepType.VALIDATE));
        workflowStepRepository.archiveWorkflowSteps(List.of(step.getId()), Instant.now());

        assertThat(workflowStepRepository.workflowStepExists(workflow.getId())).isFalse();
    }

    @Test
    void find_workflow_steps_by_ids_should_include_archived_steps() {
        Workflow workflow = persistWorkflow();
        WorkflowStep active = persistAndFlush(buildWorkflowStepEntity(workflow.getId(), 0, StepType.VALIDATE));
        WorkflowStep archived = persistAndFlush(buildWorkflowStepEntity(workflow.getId(), 1, StepType.NOTIFY));
        workflowStepRepository.archiveWorkflowSteps(List.of(archived.getId()), Instant.now());

        clearPersistenceContext();

        assertThat(workflowStepRepository.findWorkflowStepsByIds(List.of(active.getId(), archived.getId())))
            .extracting(WorkflowStep::getId).containsExactlyInAnyOrder(active.getId(), archived.getId());
        assertThat(workflowStepRepository.findWorkflowStepsByIds(List.of())).isEmpty();
    }

    @Test
    void list_all_workflow_steps_for_workflow_should_return_empty_list_for_workflow_with_no_steps() {
        Workflow workflow = persistWorkflow();

        List<WorkflowStep> steps = workflowStepRepository.listWorkflowStepsForWorkflow(workflow.getId());

        assertThat(steps).isEmpty();
    }

    @Test
    void list_all_workflow_steps_for_workflow_should_return_empty_list_for_non_existent_workflow_id() {
        List<WorkflowStep> steps = workflowStepRepository.listWorkflowStepsForWorkflow(UUID.randomUUID());

        assertThat(steps).isEmpty();
    }

    @Test
    void list_all_workflow_steps_for_workflow_should_throw_constraint_violation_for_null_id() {
        assertThrows(ConstraintViolationException.class, () -> workflowStepRepository.listWorkflowStepsForWorkflow(null));
    }

    @Test
    void update_many_should_persist_updated_fields_to_database() {
        Workflow workflow = persistWorkflow();
        WorkflowStep step1 = persistAndFlush(buildWorkflowStepEntity(workflow.getId(), 1, StepType.VALIDATE));
        WorkflowStep step2 = persistAndFlush(buildWorkflowStepEntity(workflow.getId(), 2, StepType.TRANSFORM));

        clearPersistenceContext();

        WorkflowStep update1 = loadDetached(step1.getId());
        update1.setStepOrder(10);
        update1.setConfig("{\"updated\":true}");

        WorkflowStep update2 = loadDetached(step2.getId());
        update2.setStepOrder(20);
        update2.setConfig("{\"updated\":true}");

        workflowStepRepository.updateMany(List.of(update1, update2), workflow.getId());

        clearPersistenceContext();

        WorkflowStep fromDb1 = entityManager.find(WorkflowStep.class, step1.getId());
        WorkflowStep fromDb2 = entityManager.find(WorkflowStep.class, step2.getId());

        assertThat(fromDb1.getStepOrder()).isEqualTo(10);
        assertSameJson(fromDb1.getConfig(), "{\"updated\":true}");
        assertThat(fromDb2.getStepOrder()).isEqualTo(20);
        assertSameJson(fromDb2.getConfig(), "{\"updated\":true}");
    }

    @Test
    void update_many_should_return_empty_list_for_null_input() {
        assertThat(workflowStepRepository.updateMany(null, UUID.randomUUID())).isEmpty();
    }

    @Test
    void update_many_should_return_empty_list_for_empty_input() {
        assertThat(workflowStepRepository.updateMany(List.of(), UUID.randomUUID())).isEmpty();
    }

    @Test
    void update_many_should_update_all_steps_when_count_is_not_a_multiple_of_batch_size() {
        Workflow workflow = persistWorkflow();
        int batchSize = repositorySettings.bulkUpdateBatchSize();
        int totalSteps = batchSize + 1;

        List<WorkflowStep> seeded = new ArrayList<>();
        for (int i = 0; i < totalSteps; i++) {
            seeded.add(persistAndFlush(buildWorkflowStepEntity(workflow.getId(), i, StepType.VALIDATE)));
        }

        clearPersistenceContext();

        List<WorkflowStep> updates = new ArrayList<>();
        for (WorkflowStep step : seeded) {
            WorkflowStep detached = loadDetached(step.getId());
            detached.setConfig("{\"updated\":true}");
            updates.add(detached);
        }

        workflowStepRepository.updateMany(updates, workflow.getId());

        clearPersistenceContext();

        for (WorkflowStep step : seeded) {
            WorkflowStep fromDb = entityManager.find(WorkflowStep.class, step.getId());
            assertSameJson(fromDb.getConfig(), "{\"updated\":true}");
        }
    }

    @Test
    void update_many_should_throw_database_exception_for_invalid_step_data() {
        List<WorkflowStep> updates = List.of(
            buildWorkflowStepEntity(null, 1, StepType.VALIDATE)
        );

        assertThrows(DatabaseException.class, () -> workflowStepRepository.updateMany(updates, UUID.randomUUID()));
    }

    @Test
    void delete_workflow_steps_for_workflow_should_remove_all_steps_for_workflow() {
        Workflow workflow = persistWorkflow();
        persistAndFlush(buildWorkflowStepEntity(workflow.getId(), 1, StepType.VALIDATE));
        persistAndFlush(buildWorkflowStepEntity(workflow.getId(), 2, StepType.TRANSFORM));

        workflowStepRepository.deleteWorkflowStepsForWorkflow(workflow.getId());

        clearPersistenceContext();
        assertThat(countStepsForWorkflow(workflow.getId())).isEqualTo(0);
    }

    @Test
    void delete_workflow_steps_for_workflow_should_not_affect_other_workflows_steps() {
        Workflow workflowA = persistWorkflow();
        Workflow workflowB = persistWorkflow();
        persistAndFlush(buildWorkflowStepEntity(workflowA.getId(), 1, StepType.VALIDATE));
        persistAndFlush(buildWorkflowStepEntity(workflowB.getId(), 1, StepType.VALIDATE));
        persistAndFlush(buildWorkflowStepEntity(workflowB.getId(), 2, StepType.TRANSFORM));

        workflowStepRepository.deleteWorkflowStepsForWorkflow(workflowA.getId());

        clearPersistenceContext();
        assertThat(countStepsForWorkflow(workflowA.getId())).isEqualTo(0);
        assertThat(countStepsForWorkflow(workflowB.getId())).isEqualTo(2);
    }

    @Test
    void delete_workflow_steps_for_workflow_should_not_throw_when_workflow_has_no_steps() {
        Workflow workflow = persistWorkflow();

        workflowStepRepository.deleteWorkflowStepsForWorkflow(workflow.getId());

        assertThat(countStepsForWorkflow(workflow.getId())).isEqualTo(0);
    }

    @Test
    void delete_workflow_steps_for_workflow_should_not_throw_for_non_existent_workflow_id() {
        workflowStepRepository.deleteWorkflowStepsForWorkflow(UUID.randomUUID());
    }

    @Test
    void workflow_step_exists_should_return_true_when_steps_exist() {
        Workflow workflow = persistWorkflow();
        persistAndFlush(buildWorkflowStepEntity(workflow.getId(), 1, StepType.VALIDATE));

        assertThat(workflowStepRepository.workflowStepExists(workflow.getId())).isTrue();
    }

    @Test
    void workflow_step_exists_should_return_false_when_workflow_has_no_steps() {
        Workflow workflow = persistWorkflow();

        assertThat(workflowStepRepository.workflowStepExists(workflow.getId())).isFalse();
    }

    @Test
    void workflow_step_exists_should_return_false_for_non_existent_workflow_id() {
        assertThat(workflowStepRepository.workflowStepExists(UUID.randomUUID())).isFalse();
    }
}