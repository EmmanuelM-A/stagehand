package com.ema.workerservice.steps.handlers;

import com.ema.shared.execution.StepType;
import com.ema.shared.steps.ValidateConfig;
import com.ema.workerservice.exceptions.StepFailedException;
import com.ema.workerservice.steps.StepInputResolver;
import com.ema.workerservice.steps.csv.CsvValidator;
import com.ema.workerservice.steps.domain.StepContext;
import com.ema.workerservice.steps.storage.ObjectStorage;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.util.List;

@Component
@RequiredArgsConstructor
public class ValidateStepHandler implements StepHandler {
    private final StepInputResolver stepInputResolver;
    private final CsvValidator csvValidator;
    private final ObjectStorage objectStorage;

    @Override
    public StepType type() {
        return StepType.VALIDATE;
    }

    @Override
    public void execute(StepContext context) {
        List<String> errors;

        try (Reader reader = objectStorage.read(stepInputResolver.inputKeyFor(context))) {
            errors = csvValidator.validate(reader, context.configAs(ValidateConfig.class));
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to read input file for validation", e);
        }

        if (!errors.isEmpty()) {
            throw new StepFailedException(
                String.join("; ", errors),
                "CSV_INVALID"
            );
        }
    }
}
