package com.ema.workerservice.steps.handlers;

import com.ema.shared.execution.StepType;
import com.ema.shared.steps.TransformConfig;
import com.ema.workerservice.steps.StepInputResolver;
import com.ema.workerservice.steps.csv.CsvTransformer;
import com.ema.workerservice.steps.domain.StepContext;
import com.ema.workerservice.steps.storage.ObjectStorage;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.Reader;
import java.io.StringWriter;
import java.io.UncheckedIOException;

@Component
@RequiredArgsConstructor
public class TransformStepHandler implements StepHandler {
    private final StepInputResolver stepInputResolver;
    private final ObjectStorage objectStorage;
    private final CsvTransformer csvTransformer;

    @Override
    public StepType type() {
        return StepType.TRANSFORM;
    }

    @Override
    public void execute(StepContext context) {
        StringWriter stringWriter = new StringWriter();

        try (Reader reader = objectStorage.read(stepInputResolver.inputKeyFor(context))) {
            csvTransformer.transform(reader, stringWriter, context.configAs(TransformConfig.class));
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to read input file for the transform", e);
        }

        objectStorage.write(
            StepInputResolver.transformOutputKey(context.executionId(), context.stepOrder()),
            stringWriter.toString()
        );
    }
}
