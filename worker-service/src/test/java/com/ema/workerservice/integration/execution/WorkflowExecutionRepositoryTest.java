package com.ema.workerservice.integration.execution;

import com.ema.shared.execution.JobExecutionStatus;
import com.ema.shared.execution.WorkflowExecutionStatus;
import com.ema.workerservice.execution.entities.WorkflowExecution;
import com.ema.workerservice.execution.repositories.WorkflowExecutionRepository;
import com.ema.workerservice.support.AbstractRepositoryTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class WorkflowExecutionRepositoryTest extends AbstractRepositoryTest {

    @Autowired
    private WorkflowExecutionRepository workflowExecutionRepository;

    @Test
    void find_workflow_execution_by_id_should_return_the_run() {
        UUID runId = givenRunningRun();

        assertThat(workflowExecutionRepository.findWorkflowExecutionById(runId))
            .map(WorkflowExecution::getStatus)
            .contains(WorkflowExecutionStatus.RUNNING);
    }

    @Test
    void find_workflow_execution_by_id_should_return_empty_for_an_unknown_id() {
        assertThat(workflowExecutionRepository.findWorkflowExecutionById(UUID.randomUUID())).isEmpty();
    }

    @Test
    void transition_status_should_move_a_run_in_the_expected_status_and_set_finished_at() {
        UUID runId = givenRunningRun();

        boolean changed = workflowExecutionRepository.transitionStatus(
            runId, WorkflowExecutionStatus.RUNNING, WorkflowExecutionStatus.COMPLETED
        );

        WorkflowExecution run = reload(runId);
        assertThat(changed).isTrue();
        assertThat(run.getStatus()).isEqualTo(WorkflowExecutionStatus.COMPLETED);
        assertThat(run.getFinishedAt()).isNotNull();
    }

    @Test
    void transition_status_should_leave_a_cancelled_run_unchanged() {
        UUID runId = givenRunningRun();
        fixtures.cancelRun(runId);

        boolean changed = workflowExecutionRepository.transitionStatus(
            runId, WorkflowExecutionStatus.RUNNING, WorkflowExecutionStatus.COMPLETED
        );

        assertThat(changed).isFalse();
        assertThat(reload(runId).getStatus()).isEqualTo(WorkflowExecutionStatus.CANCELLED);
    }

    @Test
    void transition_status_should_clear_finished_at_when_moving_to_an_unfinished_status() {
        UUID runId = givenRunningRun();
        workflowExecutionRepository.transitionStatus(runId, WorkflowExecutionStatus.RUNNING, WorkflowExecutionStatus.FAILED);

        workflowExecutionRepository.transitionStatus(runId, WorkflowExecutionStatus.FAILED, WorkflowExecutionStatus.RUNNING);

        WorkflowExecution run = reload(runId);
        assertThat(run.getStatus()).isEqualTo(WorkflowExecutionStatus.RUNNING);
        assertThat(run.getFinishedAt()).isNull();
    }

    @Test
    void transition_status_should_return_false_for_an_unknown_id() {
        assertThat(workflowExecutionRepository.transitionStatus(
            UUID.randomUUID(), WorkflowExecutionStatus.RUNNING, WorkflowExecutionStatus.COMPLETED
        )).isFalse();
    }

    private UUID givenRunningRun() {
        return fixtures.givenJob(JobExecutionStatus.PENDING).getExecutionId();
    }

    private WorkflowExecution reload(UUID runId) {
        entityManager.clear();
        return workflowExecutionRepository.findWorkflowExecutionById(runId).orElseThrow();
    }
}
