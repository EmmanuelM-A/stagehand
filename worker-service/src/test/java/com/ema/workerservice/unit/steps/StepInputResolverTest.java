package com.ema.workerservice.unit.steps;

import com.ema.shared.execution.StepType;
import com.ema.workerservice.exceptions.StepFailedException;
import com.ema.workerservice.files.entities.FileMetadata;
import com.ema.workerservice.files.repositories.FileMetadataRepository;
import com.ema.workerservice.steps.StepInputResolver;
import com.ema.workerservice.steps.domain.StepContext;
import com.ema.workerservice.steps.entities.WorkflowStep;
import com.ema.workerservice.steps.repositories.WorkflowStepRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.quality.Strictness;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

@ExtendWith(MockitoExtension.class)
class StepInputResolverTest {
    private static final UUID EXECUTION_ID = UUID.randomUUID();
    private static final UUID WORKFLOW_ID = UUID.randomUUID();
    private static final UUID INPUT_FILE_ID = UUID.randomUUID();
    private static final String INPUT_KEY = "uploads/user/input.csv";

    @Mock
    private WorkflowStepRepository workflowStepRepository;

    @Mock
    private FileMetadataRepository fileMetadataRepository;

    private StepInputResolver stepInputResolver;

    @BeforeEach
    void setUp() {
        stepInputResolver = new StepInputResolver(workflowStepRepository, fileMetadataRepository);
    }

    @Test
    void should_read_the_input_file_when_no_transform_comes_before_the_step() {
        givenSteps(step(1, StepType.VALIDATE), step(2, StepType.GENERATE_REPORT));
        givenInputFile();

        assertThat(stepInputResolver.inputKeyFor(context(2, INPUT_FILE_ID))).isEqualTo(INPUT_KEY);
    }

    @Test
    void should_read_the_output_of_the_transform_before_the_step() {
        givenSteps(step(1, StepType.TRANSFORM), step(2, StepType.VALIDATE), step(3, StepType.GENERATE_REPORT));

        assertThat(stepInputResolver.inputKeyFor(context(3, INPUT_FILE_ID)))
            .isEqualTo(StepInputResolver.transformOutputKey(EXECUTION_ID, 1));
    }

    @Test
    void should_read_the_output_of_the_latest_transform_when_several_come_before_the_step() {
        givenSteps(step(1, StepType.TRANSFORM), step(2, StepType.TRANSFORM), step(3, StepType.GENERATE_REPORT));

        assertThat(stepInputResolver.inputKeyFor(context(3, INPUT_FILE_ID)))
            .isEqualTo(StepInputResolver.transformOutputKey(EXECUTION_ID, 2));
    }

    @Test
    void should_ignore_the_step_itself_and_transforms_after_it() {
        givenSteps(step(1, StepType.VALIDATE), step(2, StepType.TRANSFORM), step(3, StepType.TRANSFORM));
        givenInputFile();

        assertThat(stepInputResolver.inputKeyFor(context(2, INPUT_FILE_ID))).isEqualTo(INPUT_KEY);
    }

    @Test
    void should_fail_the_step_when_the_run_has_no_input_file() {
        givenSteps(step(1, StepType.VALIDATE));

        assertThatThrownBy(() -> stepInputResolver.inputKeyFor(context(1, null)))
            .isInstanceOf(StepFailedException.class);
    }

    @Test
    void should_fail_the_step_when_the_input_file_no_longer_exists() {
        givenSteps(step(1, StepType.VALIDATE));
        when(fileMetadataRepository.findFileById(INPUT_FILE_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> stepInputResolver.inputKeyFor(context(1, INPUT_FILE_ID)))
            .isInstanceOf(StepFailedException.class);
    }

    private void givenSteps(WorkflowStep... steps) {
        when(workflowStepRepository.listWorkflowStepsForExecution(EXECUTION_ID)).thenReturn(List.of(steps));
    }

    private void givenInputFile() {
        FileMetadata file = mock(FileMetadata.class);
        when(file.getStorageKey()).thenReturn(INPUT_KEY);
        when(fileMetadataRepository.findFileById(INPUT_FILE_ID)).thenReturn(Optional.of(file));
    }

    private WorkflowStep step(int stepOrder, StepType stepType) {
        WorkflowStep step = mock(WorkflowStep.class, withSettings().strictness(Strictness.LENIENT));
        when(step.getStepOrder()).thenReturn(stepOrder);
        when(step.getStepType()).thenReturn(stepType);
        return step;
    }

    private StepContext context(int stepOrder, UUID inputFileId) {
        return new StepContext(
            UUID.randomUUID(), EXECUTION_ID, WORKFLOW_ID, UUID.randomUUID(), StepType.VALIDATE, stepOrder, null,
            inputFileId
        );
    }
}
