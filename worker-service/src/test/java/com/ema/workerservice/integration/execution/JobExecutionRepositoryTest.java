package com.ema.workerservice.integration.execution;

import com.ema.shared.execution.JobExecutionStatus;
import com.ema.shared.execution.StepType;
import com.ema.workerservice.execution.dto.UpdateJobExecution;
import com.ema.workerservice.execution.entities.JobExecution;
import com.ema.workerservice.support.AbstractRepositoryTest;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class JobExecutionRepositoryTest extends AbstractRepositoryTest {

    @Test
    void find_job_execution_by_id_should_return_the_saved_job() {
        JobExecution job = fixtures.givenJob(JobExecutionStatus.PENDING);

        assertThat(jobExecutionRepository.findJobExecutionById(job.getId()))
            .map(JobExecution::getStatus)
            .contains(JobExecutionStatus.PENDING);
    }

    @Test
    void find_job_execution_by_id_should_return_empty_for_an_unknown_id() {
        assertThat(jobExecutionRepository.findJobExecutionById(UUID.randomUUID())).isEmpty();
    }

    @Test
    void update_job_execution_should_apply_only_the_non_null_fields() {
        JobExecution job = fixtures.givenJob(JobExecutionStatus.RUNNING);

        jobExecutionRepository.updateJobExecution(job.getId(), new UpdateJobExecution(null, 2, "boom"));

        JobExecution updated = reload(job);
        assertThat(updated.getStatus()).isEqualTo(JobExecutionStatus.RUNNING);
        assertThat(updated.getAttemptCount()).isEqualTo(2);
        assertThat(updated.getLastError()).isEqualTo("boom");
        assertThat(updated.getUpdatedAt()).isNotNull();
    }

    @Test
    void update_job_execution_should_set_started_at_and_clear_finished_at_when_the_job_starts_running() {
        JobExecution job = fixtures.givenJob(JobExecutionStatus.PENDING);
        jobExecutionRepository.updateJobExecution(job.getId(), status(JobExecutionStatus.FAILED));

        jobExecutionRepository.updateJobExecution(job.getId(), status(JobExecutionStatus.RUNNING));

        JobExecution updated = reload(job);
        assertThat(updated.getStartedAt()).isNotNull();
        assertThat(updated.getFinishedAt()).isNull();
    }

    @Test
    void update_job_execution_should_set_finished_at_and_keep_started_at_when_the_job_finishes() {
        JobExecution job = fixtures.givenJob(JobExecutionStatus.PENDING);
        jobExecutionRepository.updateJobExecution(job.getId(), status(JobExecutionStatus.RUNNING));

        jobExecutionRepository.updateJobExecution(job.getId(), status(JobExecutionStatus.COMPLETED));

        JobExecution updated = reload(job);
        assertThat(updated.getStartedAt()).isNotNull();
        assertThat(updated.getFinishedAt()).isAfterOrEqualTo(updated.getStartedAt());
    }

    @Test
    void find_next_job_execution_should_return_the_job_for_the_following_step() {
        List<JobExecution> jobs = fixtures.givenRun(StepType.VALIDATE, StepType.TRANSFORM, StepType.NOTIFY);

        assertThat(jobExecutionRepository.findNextJobExecution(jobs.get(0).getExecutionId(), 1))
            .map(JobExecution::getId)
            .contains(jobs.get(1).getId());
    }

    @Test
    void find_next_job_execution_should_return_empty_after_the_last_step() {
        List<JobExecution> jobs = fixtures.givenRun(StepType.VALIDATE, StepType.TRANSFORM);

        assertThat(jobExecutionRepository.findNextJobExecution(jobs.get(0).getExecutionId(), 2)).isEmpty();
    }

    @Test
    void find_next_job_execution_should_ignore_jobs_from_other_runs() {
        List<JobExecution> jobs = fixtures.givenRun(StepType.VALIDATE);
        fixtures.givenRun(StepType.VALIDATE, StepType.TRANSFORM);

        assertThat(jobExecutionRepository.findNextJobExecution(jobs.get(0).getExecutionId(), 1)).isEmpty();
    }

    private UpdateJobExecution status(JobExecutionStatus status) {
        return new UpdateJobExecution(status, null, null);
    }

    private JobExecution reload(JobExecution job) {
        entityManager.clear();
        return jobExecutionRepository.findJobExecutionById(job.getId()).orElseThrow();
    }
}
