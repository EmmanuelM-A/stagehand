package com.ema.apigateway.integration.execution.services;

import com.ema.apigateway.auth.domain.UserRole;
import com.ema.apigateway.auth.entities.User;
import com.ema.apigateway.exceptions.BadRequestException;
import com.ema.apigateway.exceptions.ConflictException;
import com.ema.apigateway.exceptions.ForbiddenException;
import com.ema.apigateway.exceptions.NotFoundException;
import com.ema.apigateway.execution.dto.ViewableJobExecution;
import com.ema.apigateway.execution.dto.ViewableWorkflowExecution;
import com.ema.apigateway.execution.entities.JobExecution;
import com.ema.apigateway.execution.entities.WorkflowExecution;
import com.ema.apigateway.execution.messaging.JobReadyEvent;
import com.ema.apigateway.execution.services.ExecutionService;
import com.ema.apigateway.files.entities.FileMetadata;
import com.ema.apigateway.workflow.entities.Workflow;
import com.ema.apigateway.workflow.entities.WorkflowStep;
import com.ema.shared.execution.JobExecutionStatus;
import com.ema.shared.execution.StepType;
import com.ema.shared.execution.WorkflowExecutionStatus;
import com.ema.shared.messaging.JobMessage;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import com.ema.apigateway.support.AbstractPostgresTest;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;

import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

@Transactional
@RecordApplicationEvents
@Tag("integration:service")
class ExecutionServiceTest extends AbstractPostgresTest {

    @Autowired
    private ExecutionService executionService;

    @Autowired
    private ApplicationEvents events;

    @PersistenceContext
    private EntityManager entityManager;

    @Test
    void start_execution_should_create_a_running_run_with_a_pending_job_per_step() {
        User user = persistUser();
        Workflow workflow = persistWorkflowWithSteps(user.getId(), 3);

        ViewableWorkflowExecution result = executionService.startExecution(workflow.getId(), user.getId(), null);

        entityManager.clear();
        assertThat(result.status()).isEqualTo(WorkflowExecutionStatus.RUNNING);
        List<JobExecution> jobs = jobsInStepOrder(result.id());
        assertThat(jobs).hasSize(3);
        assertThat(jobs).allMatch(job -> job.getStatus() == JobExecutionStatus.PENDING);
    }

    @Test
    void start_execution_should_publish_only_the_first_step() {
        User user = persistUser();
        Workflow workflow = persistWorkflowWithSteps(user.getId(), 3);

        ViewableWorkflowExecution result = executionService.startExecution(workflow.getId(), user.getId(), null);

        JobExecution firstJob = jobsInStepOrder(result.id()).get(0);
        assertThat(publishedMessages()).containsExactly(
            new JobMessage(firstJob.getId(), result.id(), firstJob.getStepId())
        );
    }

    @Test
    void start_execution_should_reject_a_workflow_without_steps_and_save_nothing() {
        User user = persistUser();
        Workflow workflow = persistWorkflowWithSteps(user.getId(), 0);

        assertThrows(ConflictException.class, () -> executionService.startExecution(workflow.getId(), user.getId(), null));

        assertThat(countRuns(workflow.getId())).isZero();
        assertThat(publishedMessages()).isEmpty();
    }

    @Test
    void start_execution_should_reject_another_users_workflow_and_save_nothing() {
        User owner = persistUser();
        User other = persistUser();
        Workflow workflow = persistWorkflowWithSteps(owner.getId(), 2);

        assertThrows(ForbiddenException.class, () -> executionService.startExecution(workflow.getId(), other.getId(), null));

        assertThat(countRuns(workflow.getId())).isZero();
        assertThat(publishedMessages()).isEmpty();
    }

    @Test
    void start_execution_should_reject_an_unknown_workflow() {
        User user = persistUser();

        assertThrows(NotFoundException.class, () -> executionService.startExecution(UUID.randomUUID(), user.getId(), null));
    }

    @Test
    void list_executions_should_return_every_run_newest_first() throws InterruptedException {
        User user = persistUser();
        Workflow workflow = persistWorkflowWithSteps(user.getId(), 1);
        UUID first = executionService.startExecution(workflow.getId(), user.getId(), null).id();
        Thread.sleep(10);
        UUID second = executionService.startExecution(workflow.getId(), user.getId(), null).id();
        Thread.sleep(10);
        UUID third = executionService.startExecution(workflow.getId(), user.getId(), null).id();

        Page<ViewableWorkflowExecution> page = executionService.listExecutions(
            workflow.getId(), user.getId(), PageRequest.of(0, 10)
        );

        assertThat(page.getContent()).extracting(ViewableWorkflowExecution::id).containsExactly(third, second, first);
    }

    @Test
    void list_executions_should_reject_another_users_workflow() {
        User owner = persistUser();
        User other = persistUser();
        Workflow workflow = persistWorkflowWithSteps(owner.getId(), 1);

        assertThrows(ForbiddenException.class, () ->
            executionService.listExecutions(workflow.getId(), other.getId(), PageRequest.of(0, 10))
        );
    }

    @Test
    void start_execution_should_reject_an_unknown_user_and_save_nothing() {
        User owner = persistUser();
        Workflow workflow = persistWorkflowWithSteps(owner.getId(), 1);

        assertThrows(NotFoundException.class, () -> executionService.startExecution(workflow.getId(), UUID.randomUUID(), null));

        assertThat(countRuns(workflow.getId())).isZero();
        assertThat(publishedMessages()).isEmpty();
    }

    @Test
    void start_execution_should_store_the_input_file_on_the_run() {
        User user = persistUser();
        Workflow workflow = persistDataWorkflow(user.getId());
        UUID fileId = persistFile(user.getId());

        ViewableWorkflowExecution result = executionService.startExecution(workflow.getId(), user.getId(), fileId);

        assertThat(result.inputFileId()).isEqualTo(fileId);
        assertThat(findRun(result.id()).getInputFileId()).isEqualTo(fileId);
    }

    @Test
    void start_execution_should_require_a_file_for_data_steps_and_save_nothing() {
        User user = persistUser();
        Workflow workflow = persistDataWorkflow(user.getId());

        assertThrows(BadRequestException.class, () -> executionService.startExecution(workflow.getId(), user.getId(), null));

        assertThat(countRuns(workflow.getId())).isZero();
        assertThat(publishedMessages()).isEmpty();
    }

    @Test
    void start_execution_should_reject_another_users_file_and_save_nothing() {
        User user = persistUser();
        User other = persistUser();
        Workflow workflow = persistDataWorkflow(user.getId());
        UUID othersFile = persistFile(other.getId());

        assertThrows(ForbiddenException.class, () -> executionService.startExecution(workflow.getId(), user.getId(), othersFile));

        assertThat(countRuns(workflow.getId())).isZero();
        assertThat(publishedMessages()).isEmpty();
    }

    @Test
    void start_execution_should_reject_an_unknown_file_and_save_nothing() {
        User user = persistUser();
        Workflow workflow = persistDataWorkflow(user.getId());

        assertThrows(NotFoundException.class, () -> executionService.startExecution(workflow.getId(), user.getId(), UUID.randomUUID()));

        assertThat(countRuns(workflow.getId())).isZero();
        assertThat(publishedMessages()).isEmpty();
    }

    @Test
    void get_execution_should_return_the_owners_run() {
        User user = persistUser();
        Workflow workflow = persistWorkflowWithSteps(user.getId(), 1);
        WorkflowExecution run = persistRun(workflow.getId(), WorkflowExecutionStatus.RUNNING);

        ViewableWorkflowExecution result = executionService.getExecution(run.getId(), user.getId());

        assertThat(result.id()).isEqualTo(run.getId());
        assertThat(result.workflowId()).isEqualTo(workflow.getId());
        assertThat(result.status()).isEqualTo(WorkflowExecutionStatus.RUNNING);
    }

    @Test
    void get_execution_should_reject_an_unknown_run() {
        User user = persistUser();

        assertThrows(NotFoundException.class, () -> executionService.getExecution(UUID.randomUUID(), user.getId()));
    }

    @Test
    void list_jobs_for_execution_should_return_the_runs_jobs_in_step_order() {
        User user = persistUser();
        Workflow workflow = persistWorkflowWithSteps(user.getId(), 3);
        WorkflowExecution run = persistRun(workflow.getId(), WorkflowExecutionStatus.RUNNING);
        List<JobExecution> jobs = persistJobs(run, workflow.getId(),
            JobExecutionStatus.COMPLETED, JobExecutionStatus.RUNNING, JobExecutionStatus.PENDING);

        Page<ViewableJobExecution> page = executionService.listJobsForExecution(
            run.getId(), user.getId(), PageRequest.of(0, 10)
        );

        assertThat(page.getContent()).extracting(ViewableJobExecution::id)
            .containsExactly(jobs.get(0).getId(), jobs.get(1).getId(), jobs.get(2).getId());
        assertThat(page.getContent()).extracting(ViewableJobExecution::status)
            .containsExactly(JobExecutionStatus.COMPLETED, JobExecutionStatus.RUNNING, JobExecutionStatus.PENDING);
        assertThat(page.getContent()).extracting(ViewableJobExecution::stepOrder).containsExactly(1, 2, 3);
        assertThat(page.getContent()).extracting(ViewableJobExecution::stepType)
            .containsOnly(StepType.NOTIFY);
    }

    @Test
    void get_execution_snapshot_should_label_jobs_with_their_steps_even_once_archived() {
        User user = persistUser();
        Workflow workflow = persistWorkflowWithSteps(user.getId(), 2);
        WorkflowExecution run = persistRun(workflow.getId(), WorkflowExecutionStatus.COMPLETED);
        List<JobExecution> jobs = persistJobs(run, workflow.getId(),
            JobExecutionStatus.COMPLETED, JobExecutionStatus.COMPLETED);
        entityManager.createQuery("UPDATE WorkflowStep step SET step.archivedAt = CURRENT_TIMESTAMP WHERE step.workflowId = :workflowId")
            .setParameter("workflowId", workflow.getId())
            .executeUpdate();
        entityManager.clear();

        List<ViewableJobExecution> snapshotJobs = executionService.getExecutionSnapshot(run.getId(), user.getId()).jobs();

        assertThat(snapshotJobs).extracting(ViewableJobExecution::id)
            .containsExactly(jobs.get(0).getId(), jobs.get(1).getId());
        assertThat(snapshotJobs).extracting(ViewableJobExecution::stepOrder).containsExactly(1, 2);
        assertThat(snapshotJobs).extracting(ViewableJobExecution::stepType).containsOnly(StepType.NOTIFY);
    }

    @Test
    void list_jobs_for_execution_should_reject_another_users_run() {
        User owner = persistUser();
        User other = persistUser();
        Workflow workflow = persistWorkflowWithSteps(owner.getId(), 1);
        WorkflowExecution run = persistRun(workflow.getId(), WorkflowExecutionStatus.RUNNING);

        assertThrows(ForbiddenException.class, () ->
            executionService.listJobsForExecution(run.getId(), other.getId(), PageRequest.of(0, 10))
        );
    }

    @Test
    void cancel_execution_should_cancel_a_run_that_has_not_started() {
        User user = persistUser();
        Workflow workflow = persistWorkflowWithSteps(user.getId(), 1);
        WorkflowExecution run = persistRun(workflow.getId(), WorkflowExecutionStatus.PENDING);
        List<JobExecution> jobs = persistJobs(run, workflow.getId(), JobExecutionStatus.PENDING);

        executionService.cancelExecution(run.getId(), user.getId());

        entityManager.clear();
        assertThat(findRun(run.getId()).getStatus()).isEqualTo(WorkflowExecutionStatus.CANCELLED);
        assertThat(findJob(jobs.get(0)).getStatus()).isEqualTo(JobExecutionStatus.CANCELLED);
    }

    @Test
    void retry_execution_should_reject_another_users_run_and_publish_nothing() {
        User owner = persistUser();
        User other = persistUser();
        Workflow workflow = persistWorkflowWithSteps(owner.getId(), 1);
        WorkflowExecution run = persistRun(workflow.getId(), WorkflowExecutionStatus.FAILED);
        List<JobExecution> jobs = persistJobs(run, workflow.getId(), JobExecutionStatus.FAILED);

        assertThrows(ForbiddenException.class, () -> executionService.retryExecution(run.getId(), other.getId()));

        entityManager.clear();
        assertThat(findRun(run.getId()).getStatus()).isEqualTo(WorkflowExecutionStatus.FAILED);
        assertThat(findJob(jobs.get(0)).getStatus()).isEqualTo(JobExecutionStatus.FAILED);
        assertThat(publishedMessages()).isEmpty();
    }

    @Test
    void get_execution_should_reject_another_users_run() {
        User owner = persistUser();
        User other = persistUser();
        Workflow workflow = persistWorkflowWithSteps(owner.getId(), 1);
        WorkflowExecution run = persistRun(workflow.getId(), WorkflowExecutionStatus.RUNNING);

        assertThrows(ForbiddenException.class, () -> executionService.getExecution(run.getId(), other.getId()));
    }

    @Test
    void cancel_execution_should_cancel_the_run_and_its_pending_jobs_only() {
        User user = persistUser();
        Workflow workflow = persistWorkflowWithSteps(user.getId(), 3);
        WorkflowExecution run = persistRun(workflow.getId(), WorkflowExecutionStatus.RUNNING);
        List<JobExecution> jobs = persistJobs(run, workflow.getId(),
            JobExecutionStatus.RUNNING, JobExecutionStatus.PENDING, JobExecutionStatus.PENDING);

        executionService.cancelExecution(run.getId(), user.getId());

        entityManager.clear();
        assertThat(findRun(run.getId()).getStatus()).isEqualTo(WorkflowExecutionStatus.CANCELLED);
        assertThat(findRun(run.getId()).getFinishedAt()).isNotNull();
        assertThat(findJob(jobs.get(0)).getStatus()).isEqualTo(JobExecutionStatus.RUNNING);
        assertThat(findJob(jobs.get(1)).getStatus()).isEqualTo(JobExecutionStatus.CANCELLED);
        assertThat(findJob(jobs.get(2)).getStatus()).isEqualTo(JobExecutionStatus.CANCELLED);
    }

    @Test
    void cancel_execution_should_reject_a_finished_run_and_leave_it_unchanged() {
        User user = persistUser();
        Workflow workflow = persistWorkflowWithSteps(user.getId(), 1);
        WorkflowExecution run = persistRun(workflow.getId(), WorkflowExecutionStatus.COMPLETED);
        List<JobExecution> jobs = persistJobs(run, workflow.getId(), JobExecutionStatus.COMPLETED);

        assertThrows(ConflictException.class, () -> executionService.cancelExecution(run.getId(), user.getId()));

        entityManager.clear();
        assertThat(findRun(run.getId()).getStatus()).isEqualTo(WorkflowExecutionStatus.COMPLETED);
        assertThat(findJob(jobs.get(0)).getStatus()).isEqualTo(JobExecutionStatus.COMPLETED);
    }

    @Test
    void cancel_execution_should_reject_another_users_run_and_leave_it_unchanged() {
        User owner = persistUser();
        User other = persistUser();
        Workflow workflow = persistWorkflowWithSteps(owner.getId(), 1);
        WorkflowExecution run = persistRun(workflow.getId(), WorkflowExecutionStatus.RUNNING);

        assertThrows(ForbiddenException.class, () -> executionService.cancelExecution(run.getId(), other.getId()));

        entityManager.clear();
        assertThat(findRun(run.getId()).getStatus()).isEqualTo(WorkflowExecutionStatus.RUNNING);
    }

    @Test
    void retry_execution_should_reset_and_republish_only_the_failed_step() {
        User user = persistUser();
        Workflow workflow = persistWorkflowWithSteps(user.getId(), 3);
        WorkflowExecution run = persistRun(workflow.getId(), WorkflowExecutionStatus.FAILED);
        List<JobExecution> jobs = persistJobs(run, workflow.getId(),
            JobExecutionStatus.COMPLETED, JobExecutionStatus.FAILED, JobExecutionStatus.PENDING);

        executionService.retryExecution(run.getId(), user.getId());

        entityManager.clear();
        assertThat(findRun(run.getId()).getStatus()).isEqualTo(WorkflowExecutionStatus.RUNNING);
        assertThat(findJob(jobs.get(0)).getStatus()).isEqualTo(JobExecutionStatus.COMPLETED);
        assertThat(findJob(jobs.get(1)).getStatus()).isEqualTo(JobExecutionStatus.PENDING);
        assertThat(findJob(jobs.get(2)).getStatus()).isEqualTo(JobExecutionStatus.PENDING);
        assertThat(publishedMessages()).containsExactly(
            new JobMessage(jobs.get(1).getId(), run.getId(), jobs.get(1).getStepId())
        );
    }

    @Test
    void retry_execution_should_reject_a_run_that_has_not_failed_and_publish_nothing() {
        User user = persistUser();
        Workflow workflow = persistWorkflowWithSteps(user.getId(), 2);
        WorkflowExecution run = persistRun(workflow.getId(), WorkflowExecutionStatus.RUNNING);
        List<JobExecution> jobs = persistJobs(run, workflow.getId(),
            JobExecutionStatus.RUNNING, JobExecutionStatus.PENDING);

        assertThrows(ConflictException.class, () -> executionService.retryExecution(run.getId(), user.getId()));

        entityManager.clear();
        assertThat(findRun(run.getId()).getStatus()).isEqualTo(WorkflowExecutionStatus.RUNNING);
        assertThat(findJob(jobs.get(0)).getStatus()).isEqualTo(JobExecutionStatus.RUNNING);
        assertThat(publishedMessages()).isEmpty();
    }

    @Test
    void retry_execution_should_reject_a_run_whose_steps_changed_after_it_started_and_publish_nothing() {
        User user = persistUser();
        Workflow workflow = persistWorkflowWithSteps(user.getId(), 2);
        WorkflowExecution run = persistRun(workflow.getId(), WorkflowExecutionStatus.FAILED);
        List<JobExecution> jobs = persistJobs(run, workflow.getId(),
            JobExecutionStatus.COMPLETED, JobExecutionStatus.FAILED);
        markStepsChanged(workflow, run.getStartedAt().plusSeconds(60));

        assertThrows(ConflictException.class, () -> executionService.retryExecution(run.getId(), user.getId()));

        entityManager.clear();
        assertThat(findRun(run.getId()).getStatus()).isEqualTo(WorkflowExecutionStatus.FAILED);
        assertThat(findJob(jobs.get(1)).getStatus()).isEqualTo(JobExecutionStatus.FAILED);
        assertThat(publishedMessages()).isEmpty();
    }

    @Test
    void retry_execution_should_allow_a_run_whose_steps_changed_before_it_started() {
        User user = persistUser();
        Workflow workflow = persistWorkflowWithSteps(user.getId(), 2);
        WorkflowExecution run = persistRun(workflow.getId(), WorkflowExecutionStatus.FAILED);
        List<JobExecution> jobs = persistJobs(run, workflow.getId(),
            JobExecutionStatus.COMPLETED, JobExecutionStatus.FAILED);
        markStepsChanged(workflow, run.getStartedAt().minusSeconds(60));

        executionService.retryExecution(run.getId(), user.getId());

        entityManager.clear();
        assertThat(findRun(run.getId()).getStatus()).isEqualTo(WorkflowExecutionStatus.RUNNING);
        assertThat(publishedMessages()).containsExactly(
            new JobMessage(jobs.get(1).getId(), run.getId(), jobs.get(1).getStepId())
        );
    }

    @Test
    void retry_execution_should_reject_an_unknown_run() {
        User user = persistUser();

        assertThrows(NotFoundException.class, () -> executionService.retryExecution(UUID.randomUUID(), user.getId()));
    }

    private User persistUser() {
        User user = new User("user-" + UUID.randomUUID() + "@example.com", "hashed-password", UserRole.USER);
        entityManager.persist(user);
        entityManager.flush();
        return user;
    }

    private Workflow persistWorkflowWithSteps(UUID userId, int numSteps) {
        Workflow workflow = new Workflow(userId, "Workflow " + UUID.randomUUID());
        entityManager.persist(workflow);

        for (int i = 1; i <= numSteps; i++) {
            entityManager.persist(new WorkflowStep(workflow.getId(), i, StepType.NOTIFY, "{}"));
        }
        entityManager.flush();

        return workflow;
    }

    private Workflow persistDataWorkflow(UUID userId) {
        Workflow workflow = persistWorkflowWithSteps(userId, 1);
        entityManager.persist(new WorkflowStep(workflow.getId(), 2, StepType.VALIDATE, "{}"));
        entityManager.flush();
        return workflow;
    }

    private UUID persistFile(UUID userId) {
        FileMetadata file = new FileMetadata(userId, "uploads/" + userId + "/" + UUID.randomUUID() + ".csv", "data.csv", "text/csv");
        entityManager.persist(file);
        entityManager.flush();
        return file.getId();
    }

    private WorkflowExecution persistRun(UUID workflowId, WorkflowExecutionStatus status) {
        WorkflowExecution run = new WorkflowExecution(workflowId, null);
        run.setStatus(status);
        entityManager.persist(run);
        entityManager.flush();
        return run;
    }

    // One job per step of the workflow, in step order, with the given statuses.
    private List<JobExecution> persistJobs(WorkflowExecution run, UUID workflowId, JobExecutionStatus... statuses) {
        List<WorkflowStep> steps = entityManager.createQuery(
                "SELECT step FROM WorkflowStep step WHERE step.workflowId = :workflowId ORDER BY step.stepOrder ASC",
                WorkflowStep.class
            )
            .setParameter("workflowId", workflowId)
            .getResultList();

        List<JobExecution> jobs = new java.util.ArrayList<>();
        for (int i = 0; i < statuses.length; i++) {
            JobExecution job = new JobExecution(run.getId(), steps.get(i).getId());
            job.setStatus(statuses[i]);
            entityManager.persist(job);
            jobs.add(job);
        }
        entityManager.flush();

        return jobs;
    }

    private List<JobExecution> jobsInStepOrder(UUID runId) {
        return entityManager.createQuery(
                "SELECT job FROM JobExecution job, WorkflowStep step " +
                    "WHERE step.id = job.stepId AND job.executionId = :runId ORDER BY step.stepOrder ASC",
                JobExecution.class
            )
            .setParameter("runId", runId)
            .getResultList();
    }

    private long countRuns(UUID workflowId) {
        return entityManager.createQuery(
                "SELECT COUNT(run) FROM WorkflowExecution run WHERE run.workflowId = :workflowId",
                Long.class
            )
            .setParameter("workflowId", workflowId)
            .getSingleResult();
    }

    private void markStepsChanged(Workflow workflow, Instant changedAt) {
        workflow.setStepsArchivedAt(changedAt);
        entityManager.flush();
    }

    private WorkflowExecution findRun(UUID runId) {
        return entityManager.find(WorkflowExecution.class, runId);
    }

    private JobExecution findJob(JobExecution job) {
        return entityManager.find(JobExecution.class, job.getId());
    }

    private List<JobMessage> publishedMessages() {
        return events.stream(JobReadyEvent.class).map(JobReadyEvent::message).toList();
    }
}
