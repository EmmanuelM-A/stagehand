package com.ema.workerservice.integration.steps;

import com.ema.shared.execution.StepType;
import com.ema.workerservice.steps.entities.WorkflowStep;
import com.ema.workerservice.steps.repositories.WorkflowStepRepository;
import com.ema.workerservice.support.AbstractRepositoryTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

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
    void list_workflow_steps_for_workflow_should_return_only_that_workflows_steps_in_step_order() {
        UUID workflowId = fixtures.givenWorkflow();
        UUID third = fixtures.givenStep(workflowId, 3, StepType.NOTIFY);
        UUID first = fixtures.givenStep(workflowId, 1, StepType.VALIDATE);
        UUID second = fixtures.givenStep(workflowId, 2, StepType.TRANSFORM);
        fixtures.givenStep(fixtures.givenWorkflow(), 1, StepType.VALIDATE);

        assertThat(workflowStepRepository.listWorkflowStepsForWorkflow(workflowId))
            .extracting(WorkflowStep::getId)
            .containsExactly(first, second, third);
    }
}
