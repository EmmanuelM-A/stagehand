package com.ema.apigateway.integration.execution.repositories;

import com.ema.apigateway.auth.domain.UserRole;
import com.ema.apigateway.auth.entities.User;
import com.ema.apigateway.execution.entities.JobExecution;
import com.ema.apigateway.execution.entities.WorkflowExecution;
import com.ema.apigateway.execution.repositories.JobExecutionRepository;
import com.ema.apigateway.workflow.entities.Workflow;
import com.ema.apigateway.workflow.entities.WorkflowStep;
import com.ema.shared.execution.JobExecutionStatus;
import com.ema.shared.execution.StepType;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.validation.ConstraintViolationException;
import com.ema.apigateway.support.AbstractPostgresTest;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;

import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

@Transactional
@Tag("integration:db-repo")
class JobExecutionRepositoryTest extends AbstractPostgresTest {

    @Autowired
    private JobExecutionRepository jobExecutionRepository;

    @PersistenceContext
    private EntityManager entityManager;

    @Test
    void create_many_should_persist_every_job_as_pending() {
        WorkflowExecution run = persistRun();
        List<WorkflowStep> steps = persistSteps(3);
        List<JobExecution> jobs = steps.stream().map(step -> new JobExecution(run.getId(), step.getId())).toList();

        int created = jobExecutionRepository.createMany(jobs);

        assertThat(created).isEqualTo(3);
        assertThat(jobExecutionRepository.listJobExecutionsForWorkflowExecution(run.getId(), PageRequest.of(0, 10)))
            .extracting(JobExecution::getStatus)
            .containsOnly(JobExecutionStatus.PENDING);
    }

    @Test
    void create_many_should_reject_an_empty_list() {
        assertThrows(ConstraintViolationException.class, () -> jobExecutionRepository.createMany(List.of()));
    }

    @Test
    void list_job_executions_should_order_by_step_order_and_skip_other_runs() {
        WorkflowExecution run = persistRun();
        List<WorkflowStep> steps = persistSteps(3);
        // Saved out of step order to show the ordering comes from the steps, not from insertion.
        JobExecution third = persistJob(run, steps.get(2), JobExecutionStatus.PENDING);
        JobExecution first = persistJob(run, steps.get(0), JobExecutionStatus.COMPLETED);
        JobExecution second = persistJob(run, steps.get(1), JobExecutionStatus.RUNNING);
        persistJob(persistRun(), steps.get(0), JobExecutionStatus.PENDING);

        Page<JobExecution> page = jobExecutionRepository.listJobExecutionsForWorkflowExecution(
            run.getId(), PageRequest.of(0, 10)
        );

        assertThat(page.getContent()).extracting(JobExecution::getId)
            .containsExactly(first.getId(), second.getId(), third.getId());
        assertThat(page.getTotalElements()).isEqualTo(3);
    }

    @Test
    void find_first_job_execution_by_status_should_return_the_earliest_step_with_that_status() {
        WorkflowExecution run = persistRun();
        List<WorkflowStep> steps = persistSteps(3);
        persistJob(run, steps.get(0), JobExecutionStatus.COMPLETED);
        persistJob(run, steps.get(2), JobExecutionStatus.FAILED);
        JobExecution earliestFailed = persistJob(run, steps.get(1), JobExecutionStatus.FAILED);

        assertThat(jobExecutionRepository.findFirstJobExecutionByStatus(run.getId(), JobExecutionStatus.FAILED))
            .map(JobExecution::getId)
            .contains(earliestFailed.getId());
    }

    @Test
    void find_first_job_execution_by_status_should_return_empty_when_no_job_has_that_status() {
        WorkflowExecution run = persistRun();
        persistJob(run, persistSteps(1).get(0), JobExecutionStatus.COMPLETED);

        assertThat(jobExecutionRepository.findFirstJobExecutionByStatus(run.getId(), JobExecutionStatus.FAILED))
            .isEmpty();
    }

    @Test
    void reset_job_execution_should_clear_attempts_error_and_timings() {
        JobExecution job = persistJob(persistRun(), persistSteps(1).get(0), JobExecutionStatus.FAILED);
        job.setAttemptCount(5);
        job.setLastError("boom");
        job.setStartedAt(Instant.now());
        job.setFinishedAt(Instant.now());
        entityManager.flush();

        boolean reset = jobExecutionRepository.resetJobExecution(job.getId());

        entityManager.clear();
        JobExecution found = entityManager.find(JobExecution.class, job.getId());
        assertThat(reset).isTrue();
        assertThat(found.getStatus()).isEqualTo(JobExecutionStatus.PENDING);
        assertThat(found.getAttemptCount()).isZero();
        assertThat(found.getLastError()).isNull();
        assertThat(found.getStartedAt()).isNull();
        assertThat(found.getFinishedAt()).isNull();
    }

    @Test
    void reset_job_execution_should_return_false_for_an_unknown_id() {
        assertThat(jobExecutionRepository.resetJobExecution(UUID.randomUUID())).isFalse();
    }

    @Test
    void cancel_pending_job_executions_should_cancel_only_that_runs_pending_jobs() {
        WorkflowExecution run = persistRun();
        WorkflowExecution otherRun = persistRun();
        List<WorkflowStep> steps = persistSteps(3);
        JobExecution running = persistJob(run, steps.get(0), JobExecutionStatus.RUNNING);
        JobExecution pending = persistJob(run, steps.get(1), JobExecutionStatus.PENDING);
        JobExecution alsoPending = persistJob(run, steps.get(2), JobExecutionStatus.PENDING);
        JobExecution otherPending = persistJob(otherRun, steps.get(0), JobExecutionStatus.PENDING);

        int cancelled = jobExecutionRepository.cancelPendingJobExecutions(run.getId());

        entityManager.clear();
        assertThat(cancelled).isEqualTo(2);
        assertThat(statusOf(running)).isEqualTo(JobExecutionStatus.RUNNING);
        assertThat(statusOf(pending)).isEqualTo(JobExecutionStatus.CANCELLED);
        assertThat(statusOf(alsoPending)).isEqualTo(JobExecutionStatus.CANCELLED);
        assertThat(statusOf(otherPending)).isEqualTo(JobExecutionStatus.PENDING);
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

    private WorkflowExecution persistRun() {
        WorkflowExecution run = new WorkflowExecution(persistWorkflow().getId(), null);
        entityManager.persist(run);
        entityManager.flush();
        return run;
    }

    /**
     * Persists a workflow with steps numbered 1..count, returned in step order.
     */
    private List<WorkflowStep> persistSteps(int count) {
        UUID workflowId = persistWorkflow().getId();
        List<WorkflowStep> steps = new ArrayList<>();
        for (int i = 1; i <= count; i++) {
            WorkflowStep step = new WorkflowStep(workflowId, i, StepType.VALIDATE, "{}");
            entityManager.persist(step);
            steps.add(step);
        }
        entityManager.flush();
        return steps;
    }

    private JobExecution persistJob(WorkflowExecution run, WorkflowStep step, JobExecutionStatus status) {
        JobExecution job = new JobExecution(run.getId(), step.getId());
        job.setStatus(status);
        entityManager.persist(job);
        entityManager.flush();
        return job;
    }

    private JobExecutionStatus statusOf(JobExecution job) {
        return entityManager.find(JobExecution.class, job.getId()).getStatus();
    }
}
