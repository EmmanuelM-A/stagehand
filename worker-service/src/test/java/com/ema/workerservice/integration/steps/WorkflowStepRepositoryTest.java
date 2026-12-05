package com.ema.workerservice.integration.steps;

import com.ema.shared.execution.StepType;
import com.ema.workerservice.execution.entities.JobExecution;
import com.ema.workerservice.steps.entities.WorkflowStep;
import com.ema.workerservice.steps.repositories.WorkflowStepRepository;
import com.ema.workerservice.support.AbstractRepositoryTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class WorkflowStepRepositoryTest extends AbstractRepositoryTest {

    @Autowired
    private WorkflowStepRepository workflowStepRepository;

    @Test
    void find_workflow_step_by_id_should_return_the_step() {
        UUID workflowId = fixtures.givenWorkflow();
        UUID stepId = fixtures.givenStep(workflowId, 2, StepType.TRANSFORM);

        WorkflowStep step = workflowStepRepository.findWorkflowStepById(stepId).orElseThrow();

        assertThat(step.getWorkflowId()).isEqualTo(workflowId);
        assertThat(step.getStepOrder()).isEqualTo(2);
        assertThat(step.getStepType()).isEqualTo(StepType.TRANSFORM);
    }

    @Test
    void find_workflow_step_by_id_should_return_empty_for_an_unknown_id() {
        assertThat(workflowStepRepository.findWorkflowStepById(UUID.randomUUID())).isEmpty();
    }

    @Test
    void list_workflow_steps_for_execution_should_return_only_the_runs_steps_in_step_order() {
        List<JobExecution> jobs = fixtures.givenRun(StepType.VALIDATE, StepType.TRANSFORM, StepType.NOTIFY);
        UUID workflowId = workflowStepRepository.findWorkflowStepById(jobs.get(0).getStepId()).orElseThrow().getWorkflowId();
        fixtures.givenStep(workflowId, 0, StepType.VALIDATE);
        fixtures.givenRun(StepType.VALIDATE);

        assertThat(workflowStepRepository.listWorkflowStepsForExecution(jobs.get(0).getExecutionId()))
            .extracting(WorkflowStep::getId)
            .containsExactly(jobs.get(0).getStepId(), jobs.get(1).getStepId(), jobs.get(2).getStepId());
    }

    @Test
    void list_workflow_steps_for_execution_should_return_empty_for_an_unknown_run() {
        assertThat(workflowStepRepository.listWorkflowStepsForExecution(UUID.randomUUID())).isEmpty();
    }
}
