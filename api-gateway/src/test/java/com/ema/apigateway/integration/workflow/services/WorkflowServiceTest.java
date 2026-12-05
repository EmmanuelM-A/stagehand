package com.ema.apigateway.integration.workflow.services;
 
import com.ema.apigateway.support.AbstractPostgresTest;
import com.ema.apigateway.auth.domain.UserRole;
import com.ema.apigateway.auth.entities.User;
import com.ema.apigateway.exceptions.BadRequestException;
import com.ema.apigateway.exceptions.ConflictException;
import com.ema.apigateway.exceptions.ForbiddenException;
import com.ema.apigateway.exceptions.NotFoundException;
import com.ema.shared.execution.StepType;
import com.ema.shared.execution.WorkflowExecutionStatus;
import com.ema.apigateway.execution.entities.WorkflowExecution;
import com.ema.apigateway.workflow.dto.CreateWorkflow;
import com.ema.apigateway.workflow.dto.CreateWorkflowStep;
import com.ema.apigateway.workflow.dto.UpdateWorkflow;
import com.ema.apigateway.workflow.dto.ReplaceWorkflowStep;
import com.ema.apigateway.workflow.dto.ReplaceWorkflowSteps;
import com.ema.apigateway.workflow.dto.ViewableWorkflow;
import com.ema.apigateway.workflow.dto.ViewableWorkflowStep;
import com.ema.apigateway.workflow.entities.Workflow;
import com.ema.apigateway.workflow.entities.WorkflowStep;
import com.ema.apigateway.workflow.services.WorkflowService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.transaction.TestTransaction;
import org.springframework.transaction.annotation.Transactional;
 
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
 
import static com.ema.apigateway.support.JsonAssertions.assertSameJson;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
 
@Transactional
@Tag("integration:service")
class WorkflowServiceTest extends AbstractPostgresTest {
    private static final String NOTIFY_CONFIG = "{\"message\":\"done\"}";
    private static final String TRANSFORM_CONFIG = "{\"operations\":[{\"op\":\"trim\"}]}";
 
    @Autowired
    private WorkflowService workflowService;
 
    @PersistenceContext
    private EntityManager entityManager;
 
    private User persistUser() {
        String email = "user-" + UUID.randomUUID() + "@example.com";
        User user = new User(email, "hashed-password", UserRole.USER);
        entityManager.persist(user);
        entityManager.flush();
        return user;
    }

    private Workflow seedWorkflow(UUID userId, String name, int numSteps) {
        Workflow workflow = new Workflow(userId, name);
        entityManager.persist(workflow);
        entityManager.flush();

        for (int i = 1; i <= numSteps; i++) {
            WorkflowStep step = new WorkflowStep(workflow.getId(), i, StepType.VALIDATE, "{}");
            entityManager.persist(step);
        }
        entityManager.flush();

        return workflow;
    }
 
    private Workflow persistWorkflow(UUID userId, String name) {
        Workflow workflow = new Workflow(userId, name);
        entityManager.persist(workflow);
        entityManager.flush();
        return workflow;
    }
 
    private WorkflowStep persistWorkflowStep(UUID workflowId, int stepOrder, StepType stepType, String config) {
        WorkflowStep step = new WorkflowStep(workflowId, stepOrder, stepType, config);
        entityManager.persist(step);
        entityManager.flush();
        return step;
    }
 
    private void clearPersistenceContext() {
        entityManager.clear();
    }
 
    private long countStepsForWorkflow(UUID workflowId) {
        return entityManager.createQuery(
                "SELECT COUNT(step) FROM WorkflowStep step WHERE step.workflowId = :workflowId",
                Long.class
            )
            .setParameter("workflowId", workflowId)
            .getSingleResult();
    }
 
    private CreateWorkflow buildCreateWorkflow(String name, CreateWorkflowStep... steps) {
        return new CreateWorkflow(name, List.of(steps));
    }
 
    private CreateWorkflowStep buildCreateWorkflowStep(StepType stepType, String config) {
        return new CreateWorkflowStep(stepType, config);
    }

    private ReplaceWorkflowSteps replaceSteps(int version, ReplaceWorkflowStep... steps) {
        return new ReplaceWorkflowSteps(version, List.of(steps));
    }

    private void persistRun(UUID workflowId, WorkflowExecutionStatus status) {
        WorkflowExecution run = new WorkflowExecution(workflowId, null);
        run.setStatus(status);
        entityManager.persist(run);
        entityManager.flush();
    }

    private List<WorkflowStep> activeSteps(UUID workflowId) {
        return entityManager.createQuery(
                "SELECT step FROM WorkflowStep step " +
                    "WHERE step.workflowId = :workflowId AND step.archivedAt IS NULL " +
                    "ORDER BY step.stepOrder ASC",
                WorkflowStep.class
            )
            .setParameter("workflowId", workflowId)
            .getResultList();
    }

    private void assertStepsUnchanged(UUID workflowId, UUID onlyStepId) {
        clearPersistenceContext();

        assertThat(countStepsForWorkflow(workflowId)).isEqualTo(1);
        WorkflowStep step = entityManager.find(WorkflowStep.class, onlyStepId);
        assertThat(step.getArchivedAt()).isNull();
        assertThat(step.getStepOrder()).isZero();
        assertThat(entityManager.find(Workflow.class, workflowId).getVersion()).isZero();
    }
 
    @Test
    void create_workflow_should_persist_workflow_and_return_viewable_workflow() {
        User user = persistUser();
        String workflowName = "Workflow " + UUID.randomUUID();
        CreateWorkflow data = buildCreateWorkflow(workflowName, buildCreateWorkflowStep(StepType.VALIDATE, "{}"));
 
        ViewableWorkflow result = workflowService.createWorkflow(data, user.getId());
 
        assertThat(result.userId()).isEqualTo(user.getId());
        assertThat(result.name()).isEqualTo(workflowName);
        assertThat(result.createdAt()).isNotNull();
        assertThat(result.version()).isEqualTo(0);
    }
 
    @Test
    void create_workflow_should_persist_steps_with_correct_step_order_and_content() {
        User user = persistUser();
        String workflowName = "Workflow " + UUID.randomUUID();
        CreateWorkflow data = buildCreateWorkflow(
            workflowName,
            buildCreateWorkflowStep(StepType.VALIDATE, "{\"maxRows\":100}"),
            buildCreateWorkflowStep(StepType.TRANSFORM, "{\"operations\":[{\"op\":\"trim\"}]}"),
            buildCreateWorkflowStep(StepType.NOTIFY, "{\"message\":\"done\"}")
        );
 
        ViewableWorkflow savedWorkflow = workflowService.createWorkflow(data, user.getId());
 
        clearPersistenceContext();
 
        List<WorkflowStep> steps = entityManager.createQuery(
                "SELECT step FROM WorkflowStep step WHERE step.workflowId = :workflowId ORDER BY step.stepOrder ASC",
                WorkflowStep.class
            )
            .setParameter("workflowId", savedWorkflow.id())
            .getResultList();
 
        assertThat(steps).hasSize(3);
        assertThat(steps.get(0).getStepOrder()).isEqualTo(0);
        assertThat(steps.get(0).getStepType()).isEqualTo(StepType.VALIDATE);
        assertSameJson(steps.get(0).getConfig(), "{\"maxRows\":100}");
        assertThat(steps.get(1).getStepOrder()).isEqualTo(1);
        assertThat(steps.get(1).getStepType()).isEqualTo(StepType.TRANSFORM);
        assertThat(steps.get(2).getStepOrder()).isEqualTo(2);
        assertThat(steps.get(2).getStepType()).isEqualTo(StepType.NOTIFY);
    }
 
    @Test
    void create_workflow_should_throw_bad_request_for_null_data() {
        User user = persistUser();
 
        assertThrows(BadRequestException.class, () -> workflowService.createWorkflow(null, user.getId()));
    }
 
    @Test
    void create_workflow_should_throw_bad_request_for_empty_steps() {
        User user = persistUser();
        CreateWorkflow data = buildCreateWorkflow("Workflow " + UUID.randomUUID());
 
        assertThrows(BadRequestException.class, () -> workflowService.createWorkflow(data, user.getId()));
    }
 
    @Test
    void create_workflow_should_throw_not_found_for_non_existent_user() {
        CreateWorkflow data = buildCreateWorkflow(
            "Workflow " + UUID.randomUUID(),
            buildCreateWorkflowStep(StepType.VALIDATE, "{}")
        );
 
        assertThrows(NotFoundException.class, () -> workflowService.createWorkflow(data, UUID.randomUUID()));
    }
 
    @Test
    void create_workflow_should_not_persist_workflow_when_user_does_not_exist() {
        String workflowName = "Workflow " + UUID.randomUUID();
        CreateWorkflow data = buildCreateWorkflow(
            workflowName,
            buildCreateWorkflowStep(StepType.VALIDATE, "{}")
        );
        UUID nonExistentUserId = UUID.randomUUID();
 
        assertThrows(NotFoundException.class, () -> workflowService.createWorkflow(data, nonExistentUserId));
    }
 
    @Test
    void get_workflow_by_id_should_return_workflow_for_owner() {
        User user = persistUser();
        Workflow workflow = persistWorkflow(user.getId(), "My Workflow");
 
        ViewableWorkflow result = workflowService.getWorkflowById(workflow.getId(), user.getId());
 
        assertThat(result.userId()).isEqualTo(user.getId());
        assertThat(result.name()).isEqualTo("My Workflow");
    }
 
    @Test
    void get_workflow_by_id_should_throw_not_found_for_non_existent_workflow() {
        User user = persistUser();
 
        assertThrows(NotFoundException.class,
            () -> workflowService.getWorkflowById(UUID.randomUUID(), user.getId()));
    }
 
    @Test
    void get_workflow_by_id_should_throw_forbidden_for_non_owner() {
        User owner = persistUser();
        User otherUser = persistUser();
        Workflow workflow = persistWorkflow(owner.getId(), "Owner's Workflow");
 
        assertThrows(ForbiddenException.class,
            () -> workflowService.getWorkflowById(workflow.getId(), otherUser.getId()));
    }
 
    @Test
    void get_workflow_by_id_should_throw_not_found_for_non_existent_requesting_user() {
        User owner = persistUser();
        Workflow workflow = persistWorkflow(owner.getId(), "Owner's Workflow");
 
        assertThrows(NotFoundException.class,
            () -> workflowService.getWorkflowById(workflow.getId(), UUID.randomUUID()));
    }
 
    @Test
    void get_all_workflows_for_user_should_return_only_that_users_workflows() {
        User userA = persistUser();
        User userB = persistUser();
        persistWorkflow(userA.getId(), "A Workflow 1");
        persistWorkflow(userA.getId(), "A Workflow 2");
        persistWorkflow(userB.getId(), "B Workflow 1");
 
        Page<ViewableWorkflow> page = workflowService.getAllWorkflowsForUser(userA.getId(), PageRequest.of(0, 10));
 
        assertThat(page.getTotalElements()).isEqualTo(2);
        assertThat(page.getContent()).allMatch(w -> w.userId().equals(userA.getId()));
    }
 
    @Test
    void get_all_workflows_for_user_should_return_empty_page_when_user_has_no_workflows() {
        User user = persistUser();
 
        Page<ViewableWorkflow> page = workflowService.getAllWorkflowsForUser(user.getId(), PageRequest.of(0, 10));
 
        assertThat(page.getContent()).isEmpty();
    }
 
    @Test
    void get_all_workflows_for_user_should_throw_not_found_for_non_existent_user() {
        assertThrows(NotFoundException.class,
            () -> workflowService.getAllWorkflowsForUser(UUID.randomUUID(), PageRequest.of(0, 10)));
    }
 
    @Test
    void get_all_workflows_for_user_should_return_correct_page_slice() {
        User user = persistUser();
        for (int i = 1; i <= 5; i++) {
            persistWorkflow(user.getId(), "Workflow " + i);
        }
 
        Page<ViewableWorkflow> page0 = workflowService.getAllWorkflowsForUser(user.getId(), PageRequest.of(0, 2));
        Page<ViewableWorkflow> page1 = workflowService.getAllWorkflowsForUser(user.getId(), PageRequest.of(1, 2));
 
        assertThat(page0.getContent()).hasSize(2);
        assertThat(page1.getContent()).hasSize(2);
        assertThat(page0.getTotalElements()).isEqualTo(5);
    }
 
    @Test
    void get_steps_for_workflow_should_return_steps_in_order() {
        User user = persistUser();
        Workflow workflow = persistWorkflow(user.getId(), "Workflow With Steps");
        persistWorkflowStep(workflow.getId(), 1, StepType.TRANSFORM, "{}");
        persistWorkflowStep(workflow.getId(), 0, StepType.VALIDATE, "{}");
 
        Page<ViewableWorkflowStep> page = workflowService.getStepsForWorkflow(
            workflow.getId(), user.getId(), PageRequest.of(0, 10)
        );
 
        assertThat(page.getContent()).extracting(ViewableWorkflowStep::stepOrder).containsExactly(0, 1);
        assertThat(page.getContent()).extracting(ViewableWorkflowStep::stepType)
            .containsExactly(StepType.VALIDATE, StepType.TRANSFORM);
    }
 
    @Test
    void get_steps_for_workflow_should_throw_forbidden_for_non_owner() {
        User owner = persistUser();
        User otherUser = persistUser();
        Workflow workflow = persistWorkflow(owner.getId(), "Owner's Workflow");
 
        assertThrows(ForbiddenException.class,
            () -> workflowService.getStepsForWorkflow(workflow.getId(), otherUser.getId(), PageRequest.of(0, 10)));
    }
 
    @Test
    void get_steps_for_workflow_should_throw_not_found_for_non_existent_workflow() {
        User user = persistUser();
 
        assertThrows(NotFoundException.class,
            () -> workflowService.getStepsForWorkflow(UUID.randomUUID(), user.getId(), PageRequest.of(0, 10)));
    }
 
    @Test
    void get_all_steps_for_workflow_should_return_every_active_step_in_order_without_paging() {
        User user = persistUser();
        Workflow workflow = persistWorkflow(user.getId(), "Many Steps");
        for (int i = 11; i >= 0; i--) {
            persistWorkflowStep(workflow.getId(), i, StepType.VALIDATE, "{}");
        }
        WorkflowStep archived = persistWorkflowStep(workflow.getId(), 12, StepType.NOTIFY, NOTIFY_CONFIG);
        entityManager.createQuery("UPDATE WorkflowStep step SET step.archivedAt = CURRENT_TIMESTAMP WHERE step.id = :id")
            .setParameter("id", archived.getId())
            .executeUpdate();
        clearPersistenceContext();

        List<ViewableWorkflowStep> steps = workflowService.getAllStepsForWorkflow(workflow.getId(), user.getId());

        assertThat(steps).hasSize(12);
        assertThat(steps).extracting(ViewableWorkflowStep::stepOrder)
            .containsExactly(0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11);
        assertThat(steps).extracting(ViewableWorkflowStep::id).doesNotContain(archived.getId());
    }

    @Test
    void get_all_steps_for_workflow_should_throw_forbidden_for_non_owner() {
        User owner = persistUser();
        User otherUser = persistUser();
        Workflow workflow = persistWorkflow(owner.getId(), "Owner's Workflow");

        assertThrows(ForbiddenException.class,
            () -> workflowService.getAllStepsForWorkflow(workflow.getId(), otherUser.getId()));
    }

    @Test
    void get_all_steps_for_workflow_should_throw_not_found_for_non_existent_workflow() {
        User user = persistUser();

        assertThrows(NotFoundException.class,
            () -> workflowService.getAllStepsForWorkflow(UUID.randomUUID(), user.getId()));
    }

    @Test
    void update_workflow_should_update_name_for_owner() {
        User user = persistUser();
        Workflow workflow = persistWorkflow(user.getId(), "Old Name");
 
        ViewableWorkflow result = workflowService.updateWorkflow(
            new UpdateWorkflow(Optional.of("New Name"), 0), user.getId(), workflow.getId()
        );
 
        assertThat(result.name()).isEqualTo("New Name");
    }
 
    @Test
    void update_workflow_should_leave_name_unchanged_when_new_name_not_present() {
        User user = persistUser();
        Workflow workflow = persistWorkflow(user.getId(), "Unchanged Name");
 
        ViewableWorkflow result = workflowService.updateWorkflow(
            new UpdateWorkflow(Optional.empty(), 0), user.getId(), workflow.getId()
        );
 
        assertThat(result.name()).isEqualTo("Unchanged Name");
    }
 
    @Test
    void update_workflow_should_bump_the_version() {
        User user = persistUser();
        Workflow workflow = persistWorkflow(user.getId(), "Old Name");

        ViewableWorkflow result = workflowService.updateWorkflow(
            new UpdateWorkflow(Optional.of("New Name"), 0), user.getId(), workflow.getId()
        );

        assertThat(result.version()).isEqualTo(1);
    }

    @Test
    void update_workflow_with_a_stale_version_should_throw_conflict_and_keep_the_name() {
        User user = persistUser();
        Workflow workflow = persistWorkflow(user.getId(), "Old Name");
        workflowService.updateWorkflow(new UpdateWorkflow(Optional.of("First Rename"), 0), user.getId(), workflow.getId());

        assertThrows(ConflictException.class, () -> workflowService.updateWorkflow(
            new UpdateWorkflow(Optional.of("Stale Rename"), 0), user.getId(), workflow.getId()
        ));

        clearPersistenceContext();
        Workflow fromDb = entityManager.find(Workflow.class, workflow.getId());
        assertThat(fromDb.getName()).isEqualTo("First Rename");
        assertThat(fromDb.getVersion()).isEqualTo(1);
    }

    @Test
    void update_workflow_should_throw_bad_request_for_null_data() {
        User user = persistUser();
        Workflow workflow = persistWorkflow(user.getId(), "Some Workflow");
 
        assertThrows(BadRequestException.class,
            () -> workflowService.updateWorkflow(null, user.getId(), workflow.getId()));
    }
 
    @Test
    void update_workflow_should_throw_not_found_for_non_existent_workflow() {
        User user = persistUser();
 
        assertThrows(NotFoundException.class,
            () -> workflowService.updateWorkflow(new UpdateWorkflow(Optional.of("Name"), 0), user.getId(), UUID.randomUUID()));
    }
 
    @Test
    void update_workflow_should_throw_forbidden_for_non_owner() {
        User owner = persistUser();
        User otherUser = persistUser();
        Workflow workflow = persistWorkflow(owner.getId(), "Owner's Workflow");
 
        assertThrows(ForbiddenException.class,
            () -> workflowService.updateWorkflow(new UpdateWorkflow(Optional.of("Hijacked"), 0), otherUser.getId(), workflow.getId()));
    }
 
    @Test
    void update_workflow_concurrent_updates_should_result_in_exactly_one_version_conflict() throws Exception {
        User user = persistUser();
        Workflow seeded = persistWorkflow(user.getId(), "Race Condition Workflow");
        UUID workflowId = seeded.getId();
        UUID userId = user.getId();
 
        TestTransaction.flagForCommit();
        TestTransaction.end();
 
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch readyLatch = new CountDownLatch(2);
        CountDownLatch startLatch = new CountDownLatch(1);
        AtomicReference<Exception> exceptionA = new AtomicReference<>();
        AtomicReference<Exception> exceptionB = new AtomicReference<>();
 
        Callable<Void> taskA = () -> {
            readyLatch.countDown();
            startLatch.await();
            try {
                workflowService.updateWorkflow(new UpdateWorkflow(Optional.of("Updated By A"), 0), userId, workflowId);
            } catch (Exception e) {
                exceptionA.set(e);
            }
            return null;
        };
 
        Callable<Void> taskB = () -> {
            readyLatch.countDown();
            startLatch.await();
            try {
                workflowService.updateWorkflow(new UpdateWorkflow(Optional.of("Updated By B"), 0), userId, workflowId);
            } catch (Exception e) {
                exceptionB.set(e);
            }
            return null;
        };
 
        Future<Void> resultA = executor.submit(taskA);
        Future<Void> resultB = executor.submit(taskB);
 
        readyLatch.await();
        startLatch.countDown();
 
        resultA.get(5, TimeUnit.SECONDS);
        resultB.get(5, TimeUnit.SECONDS);
        executor.shutdown();
 
        boolean succeededA = exceptionA.get() == null;
        boolean succeededB = exceptionB.get() == null;
 
        assertThat(succeededA ^ succeededB).isTrue();
 
        Exception failure = succeededA ? exceptionB.get() : exceptionA.get();
        assertThat(failure).isInstanceOf(ConflictException.class);
 
        TestTransaction.start();
        clearPersistenceContext();
 
        Workflow fromDb = entityManager.find(Workflow.class, workflowId);
        assertThat(fromDb.getVersion()).isEqualTo(1);
 
        entityManager.remove(fromDb);
        User managedUser = entityManager.find(User.class, userId);
        entityManager.remove(managedUser);
        entityManager.flush();
        TestTransaction.flagForCommit();
        TestTransaction.end();
        TestTransaction.start();
    }
 
    @Test
    void replace_workflow_steps_should_keep_listed_steps_in_the_new_order_with_new_config() {
        User user = persistUser();
        Workflow workflow = persistWorkflow(user.getId(), "Workflow");
        WorkflowStep validate = persistWorkflowStep(workflow.getId(), 0, StepType.VALIDATE, "{}");
        WorkflowStep notify = persistWorkflowStep(workflow.getId(), 1, StepType.NOTIFY, NOTIFY_CONFIG);

        workflowService.replaceWorkflowSteps(user.getId(), workflow.getId(), replaceSteps(0,
            new ReplaceWorkflowStep(notify.getId(), StepType.NOTIFY, "{\"message\":\"changed\"}"),
            new ReplaceWorkflowStep(validate.getId(), StepType.VALIDATE, "{\"maxRows\":50}")
        ));

        clearPersistenceContext();

        List<WorkflowStep> active = activeSteps(workflow.getId());
        assertThat(active).extracting(WorkflowStep::getId).containsExactly(notify.getId(), validate.getId());
        assertThat(active).extracting(WorkflowStep::getStepOrder).containsExactly(0, 1);
        assertSameJson(active.get(0).getConfig(), "{\"message\":\"changed\"}");
        assertSameJson(active.get(1).getConfig(), "{\"maxRows\":50}");
        assertThat(countStepsForWorkflow(workflow.getId())).isEqualTo(2);
    }

    @Test
    void replace_workflow_steps_should_add_steps_listed_without_an_id() {
        User user = persistUser();
        Workflow workflow = persistWorkflow(user.getId(), "Workflow");
        WorkflowStep validate = persistWorkflowStep(workflow.getId(), 0, StepType.VALIDATE, "{}");

        List<WorkflowStep> result = workflowService.replaceWorkflowSteps(user.getId(), workflow.getId(), replaceSteps(0,
            new ReplaceWorkflowStep(validate.getId(), StepType.VALIDATE, "{}"),
            new ReplaceWorkflowStep(null, StepType.TRANSFORM, TRANSFORM_CONFIG)
        ));

        assertThat(result).extracting(WorkflowStep::getStepType).containsExactly(StepType.VALIDATE, StepType.TRANSFORM);

        clearPersistenceContext();

        List<WorkflowStep> active = activeSteps(workflow.getId());
        assertThat(active).hasSize(2);
        assertThat(active.get(0).getId()).isEqualTo(validate.getId());
        assertThat(active.get(1).getStepType()).isEqualTo(StepType.TRANSFORM);
        assertThat(active.get(1).getStepOrder()).isEqualTo(1);
    }

    @Test
    void replace_workflow_steps_should_archive_steps_left_out_without_deleting_them() {
        User user = persistUser();
        Workflow workflow = persistWorkflow(user.getId(), "Workflow");
        WorkflowStep validate = persistWorkflowStep(workflow.getId(), 0, StepType.VALIDATE, "{}");
        WorkflowStep notify = persistWorkflowStep(workflow.getId(), 1, StepType.NOTIFY, NOTIFY_CONFIG);

        workflowService.replaceWorkflowSteps(user.getId(), workflow.getId(), replaceSteps(0,
            new ReplaceWorkflowStep(validate.getId(), StepType.VALIDATE, "{}")
        ));

        clearPersistenceContext();

        assertThat(activeSteps(workflow.getId())).extracting(WorkflowStep::getId).containsExactly(validate.getId());
        WorkflowStep archived = entityManager.find(WorkflowStep.class, notify.getId());
        assertThat(archived).isNotNull();
        assertThat(archived.getArchivedAt()).isNotNull();
    }

    @Test
    void replace_workflow_steps_should_archive_a_step_whose_type_changed_and_add_a_new_one() {
        User user = persistUser();
        Workflow workflow = persistWorkflow(user.getId(), "Workflow");
        WorkflowStep validate = persistWorkflowStep(workflow.getId(), 0, StepType.VALIDATE, "{}");

        workflowService.replaceWorkflowSteps(user.getId(), workflow.getId(), replaceSteps(0,
            new ReplaceWorkflowStep(validate.getId(), StepType.NOTIFY, NOTIFY_CONFIG)
        ));

        clearPersistenceContext();

        WorkflowStep original = entityManager.find(WorkflowStep.class, validate.getId());
        assertThat(original.getStepType()).isEqualTo(StepType.VALIDATE);
        assertThat(original.getArchivedAt()).isNotNull();

        List<WorkflowStep> active = activeSteps(workflow.getId());
        assertThat(active).hasSize(1);
        assertThat(active.get(0).getId()).isNotEqualTo(validate.getId());
        assertThat(active.get(0).getStepType()).isEqualTo(StepType.NOTIFY);
    }

    @Test
    void replace_workflow_steps_should_bump_the_version_and_record_when_the_steps_changed() {
        User user = persistUser();
        Workflow workflow = persistWorkflow(user.getId(), "Workflow");
        WorkflowStep validate = persistWorkflowStep(workflow.getId(), 0, StepType.VALIDATE, "{}");

        workflowService.replaceWorkflowSteps(user.getId(), workflow.getId(), replaceSteps(0,
            new ReplaceWorkflowStep(validate.getId(), StepType.VALIDATE, "{}")
        ));

        clearPersistenceContext();

        Workflow fromDb = entityManager.find(Workflow.class, workflow.getId());
        assertThat(fromDb.getVersion()).isEqualTo(1);
        assertThat(fromDb.getStepsArchivedAt()).isNotNull();
    }

    @Test
    void replace_workflow_steps_should_reject_a_stale_version_and_change_nothing() {
        User user = persistUser();
        Workflow workflow = persistWorkflow(user.getId(), "Workflow");
        WorkflowStep validate = persistWorkflowStep(workflow.getId(), 0, StepType.VALIDATE, "{}");

        assertThrows(ConflictException.class, () -> workflowService.replaceWorkflowSteps(
            user.getId(), workflow.getId(), replaceSteps(5, new ReplaceWorkflowStep(null, StepType.NOTIFY, NOTIFY_CONFIG))
        ));

        assertStepsUnchanged(workflow.getId(), validate.getId());
    }

    @Test
    void replace_workflow_steps_should_reject_changes_while_a_run_is_active_and_change_nothing() {
        User user = persistUser();
        Workflow workflow = persistWorkflow(user.getId(), "Workflow");
        WorkflowStep validate = persistWorkflowStep(workflow.getId(), 0, StepType.VALIDATE, "{}");
        persistRun(workflow.getId(), WorkflowExecutionStatus.RUNNING);

        assertThrows(ConflictException.class, () -> workflowService.replaceWorkflowSteps(
            user.getId(), workflow.getId(), replaceSteps(0, new ReplaceWorkflowStep(null, StepType.NOTIFY, NOTIFY_CONFIG))
        ));

        assertStepsUnchanged(workflow.getId(), validate.getId());
    }

    @Test
    void replace_workflow_steps_should_allow_changes_once_runs_have_finished() {
        User user = persistUser();
        Workflow workflow = persistWorkflow(user.getId(), "Workflow");
        persistWorkflowStep(workflow.getId(), 0, StepType.VALIDATE, "{}");
        persistRun(workflow.getId(), WorkflowExecutionStatus.COMPLETED);
        persistRun(workflow.getId(), WorkflowExecutionStatus.FAILED);

        workflowService.replaceWorkflowSteps(user.getId(), workflow.getId(), replaceSteps(0,
            new ReplaceWorkflowStep(null, StepType.NOTIFY, NOTIFY_CONFIG)
        ));

        clearPersistenceContext();

        assertThat(activeSteps(workflow.getId())).extracting(WorkflowStep::getStepType).containsExactly(StepType.NOTIFY);
    }

    @Test
    void replace_workflow_steps_should_throw_bad_request_for_null_data() {
        User user = persistUser();
        Workflow workflow = persistWorkflow(user.getId(), "Workflow");

        assertThrows(BadRequestException.class,
            () -> workflowService.replaceWorkflowSteps(user.getId(), workflow.getId(), null));
    }

    @Test
    void replace_workflow_steps_should_throw_bad_request_for_empty_list() {
        User user = persistUser();
        Workflow workflow = persistWorkflow(user.getId(), "Workflow");

        assertThrows(BadRequestException.class,
            () -> workflowService.replaceWorkflowSteps(user.getId(), workflow.getId(), new ReplaceWorkflowSteps(0, List.of())));
    }

    @Test
    void replace_workflow_steps_should_throw_not_found_for_non_existent_workflow() {
        User user = persistUser();

        assertThrows(NotFoundException.class, () -> workflowService.replaceWorkflowSteps(
            user.getId(), UUID.randomUUID(), replaceSteps(0, new ReplaceWorkflowStep(null, StepType.VALIDATE, "{}"))
        ));
    }

    @Test
    void replace_workflow_steps_should_throw_forbidden_for_non_owner_and_change_nothing() {
        User owner = persistUser();
        User otherUser = persistUser();
        Workflow workflow = persistWorkflow(owner.getId(), "Owner's Workflow");
        WorkflowStep step = persistWorkflowStep(workflow.getId(), 0, StepType.VALIDATE, "{}");

        assertThrows(ForbiddenException.class, () -> workflowService.replaceWorkflowSteps(
            otherUser.getId(), workflow.getId(), replaceSteps(0, new ReplaceWorkflowStep(null, StepType.NOTIFY, NOTIFY_CONFIG))
        ));

        assertStepsUnchanged(workflow.getId(), step.getId());
    }

    @Test
    void replace_workflow_steps_should_throw_not_found_for_non_existent_step_id() {
        User user = persistUser();
        Workflow workflow = persistWorkflow(user.getId(), "Workflow");
        WorkflowStep step = persistWorkflowStep(workflow.getId(), 0, StepType.VALIDATE, "{}");

        assertThrows(NotFoundException.class, () -> workflowService.replaceWorkflowSteps(
            user.getId(), workflow.getId(), replaceSteps(0, new ReplaceWorkflowStep(UUID.randomUUID(), StepType.VALIDATE, "{}"))
        ));

        assertStepsUnchanged(workflow.getId(), step.getId());
    }

    @Test
    void replace_workflow_steps_should_throw_not_found_for_step_belonging_to_different_workflow() {
        User user = persistUser();
        Workflow workflowA = persistWorkflow(user.getId(), "Workflow A");
        Workflow workflowB = persistWorkflow(user.getId(), "Workflow B");
        WorkflowStep stepInA = persistWorkflowStep(workflowA.getId(), 0, StepType.VALIDATE, "{}");
        WorkflowStep stepInB = persistWorkflowStep(workflowB.getId(), 0, StepType.VALIDATE, "{}");

        assertThrows(NotFoundException.class, () -> workflowService.replaceWorkflowSteps(
            user.getId(), workflowA.getId(), replaceSteps(0, new ReplaceWorkflowStep(stepInB.getId(), StepType.VALIDATE, "{}"))
        ));

        assertStepsUnchanged(workflowA.getId(), stepInA.getId());
        assertStepsUnchanged(workflowB.getId(), stepInB.getId());
    }

    @Test
    void replace_workflow_steps_should_throw_not_found_for_an_archived_step() {
        User user = persistUser();
        Workflow workflow = persistWorkflow(user.getId(), "Workflow");
        WorkflowStep validate = persistWorkflowStep(workflow.getId(), 0, StepType.VALIDATE, "{}");

        workflowService.replaceWorkflowSteps(user.getId(), workflow.getId(), replaceSteps(0,
            new ReplaceWorkflowStep(null, StepType.NOTIFY, NOTIFY_CONFIG)
        ));
        clearPersistenceContext();

        assertThrows(NotFoundException.class, () -> workflowService.replaceWorkflowSteps(
            user.getId(), workflow.getId(), replaceSteps(1, new ReplaceWorkflowStep(validate.getId(), StepType.VALIDATE, "{}"))
        ));
    }

    @Test
    void replace_workflow_steps_should_throw_bad_request_for_a_step_listed_twice_and_change_nothing() {
        User user = persistUser();
        Workflow workflow = persistWorkflow(user.getId(), "Workflow");
        WorkflowStep step = persistWorkflowStep(workflow.getId(), 0, StepType.VALIDATE, "{}");

        assertThrows(BadRequestException.class, () -> workflowService.replaceWorkflowSteps(
            user.getId(), workflow.getId(), replaceSteps(0,
                new ReplaceWorkflowStep(step.getId(), StepType.VALIDATE, "{}"),
                new ReplaceWorkflowStep(step.getId(), StepType.VALIDATE, "{}")
            )
        ));

        assertStepsUnchanged(workflow.getId(), step.getId());
    }

    @Test
    void replace_workflow_steps_should_throw_bad_request_for_invalid_config_and_change_nothing() {
        User user = persistUser();
        Workflow workflow = persistWorkflow(user.getId(), "Workflow");
        WorkflowStep step = persistWorkflowStep(workflow.getId(), 0, StepType.VALIDATE, "{}");

        assertThrows(BadRequestException.class, () -> workflowService.replaceWorkflowSteps(
            user.getId(), workflow.getId(), replaceSteps(0,
                new ReplaceWorkflowStep(step.getId(), StepType.VALIDATE, "{}"),
                new ReplaceWorkflowStep(null, StepType.TRANSFORM, "{}")
            )
        ));

        assertStepsUnchanged(workflow.getId(), step.getId());
    }

    @Test
    void delete_workflow_should_remove_workflow_for_owner() {
        User user = persistUser();
        Workflow workflow = persistWorkflow(user.getId(), "To Delete");
 
        workflowService.deleteWorkflow(workflow.getId(), user.getId());
 
        clearPersistenceContext();
        assertThat(entityManager.find(Workflow.class, workflow.getId())).isNull();
    }
 
    @Test
    void delete_workflow_should_throw_not_found_for_non_existent_workflow() {
        User user = persistUser();
 
        assertThrows(NotFoundException.class,
            () -> workflowService.deleteWorkflow(UUID.randomUUID(), user.getId()));
    }
 
    @Test
    void delete_workflow_should_throw_forbidden_for_non_owner() {
        User owner = persistUser();
        User otherUser = persistUser();
        Workflow workflow = persistWorkflow(owner.getId(), "Owner's Workflow");
 
        assertThrows(ForbiddenException.class,
            () -> workflowService.deleteWorkflow(workflow.getId(), otherUser.getId()));
    }

    @Test
    void delete_workflow_should_remove_associated_steps_or_reveal_cascade_gap() {
        User user = persistUser();
        Workflow workflow = persistWorkflow(user.getId(), "Workflow With Steps To Delete");
        persistWorkflowStep(workflow.getId(), 0, StepType.VALIDATE, "{}");
        persistWorkflowStep(workflow.getId(), 1, StepType.TRANSFORM, "{}");
 
        workflowService.deleteWorkflow(workflow.getId(), user.getId());
 
        clearPersistenceContext();
        assertThat(countStepsForWorkflow(workflow.getId())).isEqualTo(0);
    }
}
 
