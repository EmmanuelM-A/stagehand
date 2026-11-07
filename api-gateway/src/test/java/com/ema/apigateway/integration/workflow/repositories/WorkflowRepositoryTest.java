package com.ema.apigateway.integration.workflow.repositories;

import com.ema.apigateway.support.AbstractPostgresTest;
import com.ema.apigateway.support.TestUsers;
import com.ema.apigateway.exceptions.ConflictException;
import com.ema.apigateway.workflow.entities.Workflow;
import com.ema.apigateway.workflow.repositories.WorkflowRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.validation.ConstraintViolationException;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.transaction.TestTransaction;
import org.springframework.test.util.ReflectionTestUtils;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

@Transactional
@Tag("integration:db-repo")
class WorkflowRepositoryTest extends AbstractPostgresTest {

    @Autowired
    private WorkflowRepository workflowRepository;

    @PersistenceContext
    private EntityManager entityManager;

    // ////////////////////////////////////// HELPER METHODS //////////////////////////////////////

    private Workflow buildWorkflowEntity(UUID userId, String name) {
        return new Workflow(userId, name);
    }

    private Workflow persistAndFlush(Workflow workflow) {
        try {
            entityManager.persist(workflow);
            entityManager.flush();
            return workflow;
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private long countRowsForUser(UUID userId) {
        try {
            return entityManager.createQuery(
                    "SELECT COUNT(w) FROM Workflow w " +
                        "WHERE w.userId = :userId",
                    Long.class
                )
                .setParameter("userId", userId)
                .getSingleResult();
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private void clearPersistenceContext() {
        entityManager.clear();
    }

    /**
     * Loads a workflow from the database and detaches it from the persistence context, so that
     * it can be used in a test that simulates a detached entity being updated.
     */
    private Workflow loadDetached(UUID id) {
        Workflow found = entityManager.find(Workflow.class, id);
        entityManager.detach(found);
        return found;
    }

    /**
     * Builds a workflow entity with the given userId, name, and id. This is useful for testing
     * update scenarios where you need to simulate a detached entity with a specific ID.
     */
    private Workflow buildWorkflowWithId(UUID userId, UUID workflowId) {
        Workflow workflow = buildWorkflowEntity(userId, "Ghost");
        ReflectionTestUtils.setField(workflow, "id", workflowId);
        return workflow;
    }

    // ////////////////////////////////////////// create //////////////////////////////////////////

    @Test
    void create_should_persist_and_assign_id() {
        Workflow workflow = buildWorkflowEntity(TestUsers.persistUser(entityManager), "Test Workflow");

        Workflow result = workflowRepository.create(workflow);

        assertThat(result.getId()).isNotNull();
        assertThat(result.getUserId()).isEqualTo(workflow.getUserId());
        assertThat(result.getName()).isEqualTo(workflow.getName());

        assertThat(result.getVersion()).isEqualTo(0);
    }

    // //////////////////////////////////// findWorkflowById ////////////////////////////////////

    @Test
    void find_workflow_by_id_should_return_workflow() {
        Workflow workflow = buildWorkflowEntity(TestUsers.persistUser(entityManager), "Test Workflow");
        persistAndFlush(workflow);

        clearPersistenceContext();

        Optional<Workflow> workflowFound = workflowRepository.findWorkflowById(workflow.getId());

        assertThat(workflowFound).isPresent();

        Workflow found = workflowFound.get();

        assertThat(found.getId()).isEqualTo(workflow.getId());
        assertThat(found.getUserId()).isEqualTo(workflow.getUserId());
        assertThat(found.getName()).isEqualTo(workflow.getName());
    }

    @Test
    void find_workflow_should_return_empty_for_non_existing_id() {
        Optional<Workflow> workflowFound = workflowRepository.findWorkflowById(UUID.randomUUID());
        assertThat(workflowFound).isEmpty();
    }

    @Test
    void find_workflow_should_throw_exception_for_invalid_id() {
        assertThrows(ConstraintViolationException.class, () -> workflowRepository.findWorkflowById(null));
    }

    // ///////////////////////////////// listWorkflowsForUser /////////////////////////////////

    @Test
    void list_workflows_for_user_should_return_paged_results() {
        UUID userId = TestUsers.persistUser(entityManager);

        List<Workflow> workflows = List.of(
            buildWorkflowEntity(userId, "Workflow 1"),
            buildWorkflowEntity(userId, "Workflow 2"),
            buildWorkflowEntity(userId, "Workflow 3")
        );

        workflows.forEach(this::persistAndFlush);

        clearPersistenceContext();

        Page<Workflow> page = workflowRepository.listWorkflowsForUser(
            userId, PageRequest.of(0, 10)
        );

        assertThat(page.getTotalElements()).isEqualTo(3);
        assertThat(page.getContent()).hasSize(3);
    }

    @Test
    void list_workflows_for_user_should_return_only_that_users_workflows() {
        UUID userA = TestUsers.persistUser(entityManager);
        UUID userB = TestUsers.persistUser(entityManager);

        List<Workflow> workflowsA = List.of(
            buildWorkflowEntity(userA, "Workflow A1"),
            buildWorkflowEntity(userA, "Workflow A2"),
            buildWorkflowEntity(userA, "Workflow A3")
        );

        List<Workflow> workflowsB = List.of(
            buildWorkflowEntity(userB, "Workflow B1"),
            buildWorkflowEntity(userB, "Workflow B2")
        );

        workflowsA.forEach(this::persistAndFlush);
        workflowsB.forEach(this::persistAndFlush);

        clearPersistenceContext();

        Page<Workflow> pageA = workflowRepository.listWorkflowsForUser(
            userA, PageRequest.of(0, 10)
        );

        assertThat(pageA.getTotalElements()).isEqualTo(3);
        assertThat(pageA.getContent()).allMatch(wf -> wf.getUserId().equals(userA));
    }

    @Test
    void list_workflows_for_user_should_return_the_correct_page_slice() {
        UUID userId = TestUsers.persistUser(entityManager);

        List<Workflow> workflows = List.of(
            buildWorkflowEntity(userId, "Workflow 1"),
            buildWorkflowEntity(userId, "Workflow 2"),
            buildWorkflowEntity(userId, "Workflow 3"),
            buildWorkflowEntity(userId, "Workflow 4"),
            buildWorkflowEntity(userId, "Workflow 5")
        );

        workflows.forEach(this::persistAndFlush);

        clearPersistenceContext();

        Page<Workflow> page0 = workflowRepository.listWorkflowsForUser(
            userId, PageRequest.of(0, 2)
        );

        Page<Workflow> page1 = workflowRepository.listWorkflowsForUser(
            userId, PageRequest.of(1, 2)
        );

        Page<Workflow> page2 = workflowRepository.listWorkflowsForUser(
            userId, PageRequest.of(2, 2)
        );

        assertThat(page0.getContent()).hasSize(2);
        assertThat(page1.getContent()).hasSize(2);
        assertThat(page2.getContent()).hasSize(1);

        assertThat(page0.getTotalElements()).isEqualTo(5);
        assertThat(page1.getTotalElements()).isEqualTo(5);
        assertThat(page2.getTotalElements()).isEqualTo(5);

        assertThat(page0.getContent()).extracting(Workflow::getId)
            .doesNotContainAnyElementsOf(page1.getContent().stream().map(Workflow::getId).toList());
        assertThat(page0.getContent()).extracting(Workflow::getId)
            .doesNotContainAnyElementsOf(page2.getContent().stream().map(Workflow::getId).toList());
    }

    @Test
    void list_workflows_for_user_should_return_empty_list_if_user_has_no_workflows() {
        UUID userId = TestUsers.persistUser(entityManager);

        Page<Workflow> page = workflowRepository.listWorkflowsForUser(
            userId, PageRequest.of(0, 10)
        );

        assertThat(page.getContent()).isEmpty();
        assertThat(page.getTotalElements()).isEqualTo(0);
    }

    @Test
    void list_workflows_for_user_should_return_empty_content_for_page_beyond_available_data() {
        UUID userId = TestUsers.persistUser(entityManager);

        List<Workflow> workflows = List.of(
            buildWorkflowEntity(userId, "Workflow 1"),
            buildWorkflowEntity(userId, "Workflow 2")
        );

        workflows.forEach(this::persistAndFlush);

        clearPersistenceContext();

        Page<Workflow> page = workflowRepository.listWorkflowsForUser(
            userId, PageRequest.of(5, 10)
        );

        assertThat(page.getContent()).isEmpty();
        assertThat(page.getTotalElements()).isEqualTo(2);
    }

    // ///////////////////////////////// deleteWorkflowById /////////////////////////////////

    @Test
    void delete_workflow_by_id_should_return_true_for_existing_id() {
        Workflow seeded = persistAndFlush(buildWorkflowEntity(TestUsers.persistUser(entityManager), "To Delete"));

        boolean result = workflowRepository.deleteWorkflowById(seeded.getId());

        assertThat(result).isTrue();
    }

    @Test
    void delete_workflow_by_id_should_remove_workflow_from_database() {
        Workflow seeded = persistAndFlush(buildWorkflowEntity(TestUsers.persistUser(entityManager), "To Delete"));

        workflowRepository.deleteWorkflowById(seeded.getId());

        clearPersistenceContext();

        assertThat(entityManager.find(Workflow.class, seeded.getId())).isNull();
    }

    @Test
    void delete_workflow_by_id_should_return_false_for_non_existent_id() {
        boolean result = workflowRepository.deleteWorkflowById(UUID.randomUUID());

        assertThat(result).isFalse();
    }

    @Test
    void delete_workflow_by_id_should_not_change_row_count_for_non_existent_id() {
        UUID userId = TestUsers.persistUser(entityManager);
        persistAndFlush(buildWorkflowEntity(userId, "Untouched"));

        clearPersistenceContext();

        long before = countRowsForUser(userId);

        workflowRepository.deleteWorkflowById(UUID.randomUUID());

        long after = countRowsForUser(userId);

        assertThat(after).isEqualTo(before);
    }

    // ///////////////////////////////////// updateWorkflow /////////////////////////////////////

    @Test
    void update_workflow_should_change_name_for_correct_version() {
        UUID userId = TestUsers.persistUser(entityManager);
        Workflow seeded = persistAndFlush(buildWorkflowEntity(userId, "Old Name"));
        int seededVersion = seeded.getVersion();

        clearPersistenceContext();

        Workflow toUpdate = loadDetached(seeded.getId());
        toUpdate.setName("New Name");

        workflowRepository.updateWorkflow(toUpdate, seeded.getUserId());

        clearPersistenceContext();

        Workflow fromDb = entityManager.find(Workflow.class, seeded.getId());
        assertThat(fromDb.getName()).isEqualTo("New Name");
        assertThat(fromDb.getVersion()).isEqualTo(seededVersion + 1);
        assertThat(seededVersion).isEqualTo(0); // sanity check the assumed starting version
    }

    @Test
    void update_workflow_should_increment_version_for_correct_version() {
        UUID userId = TestUsers.persistUser(entityManager);
        Workflow seeded = persistAndFlush(buildWorkflowEntity(userId, "Old Name"));
        int seededVersion = seeded.getVersion();

        clearPersistenceContext();

        Workflow toUpdate = loadDetached(seeded.getId());
        toUpdate.setName("New Name");
        workflowRepository.updateWorkflow(toUpdate, userId);

        clearPersistenceContext();

        Workflow fromDb = entityManager.find(Workflow.class, seeded.getId());
        assertThat(fromDb.getVersion()).isEqualTo(seededVersion + 1);
    }

    @Test
    void update_workflow_should_throw_exception_for_stale_version() {
        UUID userId = TestUsers.persistUser(entityManager);
        Workflow seeded = persistAndFlush(buildWorkflowEntity(userId, "Name"));

        clearPersistenceContext();

        Workflow staleUpdate = loadDetached(seeded.getId());
        staleUpdate.setVersion(staleUpdate.getVersion() + 5);

        assertThrows(ConflictException.class, () -> workflowRepository.updateWorkflow(staleUpdate, userId));
    }

    @Test
    void update_workflow_should_throw_exception_for_wrong_user_id() {
        UUID ownerUserId = TestUsers.persistUser(entityManager);
        UUID otherUserId = TestUsers.persistUser(entityManager);
        Workflow seeded = persistAndFlush(buildWorkflowEntity(ownerUserId, "Name"));

        clearPersistenceContext();

        Workflow toUpdate = loadDetached(seeded.getId());
        toUpdate.setName("Changed Name");

        assertThrows(ConflictException.class, () -> workflowRepository.updateWorkflow(toUpdate, otherUserId));
    }

    @Test
    void update_workflow_should_not_change_workflow_for_wrong_user_id() {
        UUID ownerUserId = TestUsers.persistUser(entityManager);
        UUID otherUserId = TestUsers.persistUser(entityManager);
        Workflow seeded = persistAndFlush(buildWorkflowEntity(ownerUserId, "Name"));

        clearPersistenceContext();

        Workflow toUpdate = loadDetached(seeded.getId());
        toUpdate.setName("Changed Name");

        try {
            workflowRepository.updateWorkflow(toUpdate, otherUserId);
        } catch (Exception ignored) {
            // the exception itself is covered by update_workflow_should_throw_exception_for_wrong_user_id
        }

        clearPersistenceContext();

        Workflow fromDb = entityManager.find(Workflow.class, seeded.getId());
        assertThat(fromDb.getName()).isEqualTo("Name");
    }

    @Test
    void update_workflow_should_throw_exception_for_non_existent_workflow_id() {
        UUID userId = TestUsers.persistUser(entityManager);

        Workflow toUpdate = buildWorkflowWithId(userId, UUID.randomUUID());

        assertThrows(ConflictException.class, () -> workflowRepository.updateWorkflow(toUpdate, userId));
    }

    @Test
    void update_workflow_should_allow_only_one_concurrent_update_to_succeed() throws Exception {
        UUID userId = TestUsers.persistUser(entityManager);
        Workflow seeded = persistAndFlush(buildWorkflowEntity(userId, "Race Condition Workflow"));
        UUID workflowId = seeded.getId();
        int seededVersion = seeded.getVersion();

        TestTransaction.flagForCommit();
        TestTransaction.end();

        // Each thread loads and detaches its own copy on its own EntityManager.
        // Sharing one mutated Workflow instance across two threads would be a race
        // on the test object itself, separate from the race we are actually testing.
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch readyLatch = new CountDownLatch(2);
        CountDownLatch startLatch = new CountDownLatch(1);

        Callable<Boolean> taskA = () -> {
            Workflow updateA = loadDetached(workflowId);
            updateA.setName("Updated By Thread A");

            readyLatch.countDown();
            startLatch.await();
            try {
                workflowRepository.updateWorkflow(updateA, userId);
                return true;
            } catch (Exception e) {
                return false;
            }
        };

        Callable<Boolean> taskB = () -> {
            Workflow updateB = loadDetached(workflowId);
            updateB.setName("Updated By Thread B");

            readyLatch.countDown();
            startLatch.await();
            try {
                workflowRepository.updateWorkflow(updateB, userId);
                return true;
            } catch (Exception e) {
                return false;
            }
        };

        Future<Boolean> resultA = executor.submit(taskA);
        Future<Boolean> resultB = executor.submit(taskB);

        readyLatch.await();
        startLatch.countDown();

        boolean succeededA = resultA.get(5, TimeUnit.SECONDS);
        boolean succeededB = resultB.get(5, TimeUnit.SECONDS);
        executor.shutdown();

        assertThat(succeededA ^ succeededB).isTrue();

        TestTransaction.start();
        clearPersistenceContext();

        Workflow fromDb = entityManager.find(Workflow.class, workflowId);
        assertThat(fromDb.getVersion()).isEqualTo(seededVersion + 1);

        // The seed row was committed outside the test's own transaction, so it will
        // not roll back automatically. Delete it explicitly here.
        entityManager.remove(fromDb);
        entityManager.flush();
        TestTransaction.flagForCommit();
        TestTransaction.end();
        TestTransaction.start();
    }

    // ///////////////////////////////////// workflowExists /////////////////////////////////////

    @Test
    void workflow_exists_should_return_true_for_existing_id() {
        Workflow seeded = persistAndFlush(buildWorkflowEntity(TestUsers.persistUser(entityManager), "Exists"));

        assertThat(workflowRepository.workflowExists(seeded.getId())).isTrue();
    }

    @Test
    void workflow_exists_should_return_false_for_non_existent_id() {
        assertThat(workflowRepository.workflowExists(UUID.randomUUID())).isFalse();
    }

    // //////////////////////////////////// performance (optional) ////////////////////////////////////

    // Catches missing indexes on workflow.userId, which a mocked test would never reveal.
    @Test
    void list_workflows_for_user_should_perform_within_reasonable_time_for_large_dataset() {
        UUID userId = TestUsers.persistUser(entityManager);
        int totalWorkflows = 500;

        for (int i = 0; i < totalWorkflows; i++) {
            entityManager.persist(buildWorkflowEntity(userId, "Workflow " + i));
        }
        entityManager.flush();
        clearPersistenceContext();

        long startTime = System.currentTimeMillis();
        Page<Workflow> page = workflowRepository.listWorkflowsForUser(userId, PageRequest.of(0, 20));
        long elapsedMs = System.currentTimeMillis() - startTime;

        assertThat(page.getContent()).hasSize(20);
        assertThat(page.getTotalElements()).isEqualTo(totalWorkflows);
        assertThat(elapsedMs).isLessThan(1000);
    }
}