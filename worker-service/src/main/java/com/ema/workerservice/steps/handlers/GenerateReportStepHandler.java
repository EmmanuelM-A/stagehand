package com.ema.workerservice.steps.handlers;

import com.ema.shared.execution.StepType;
import com.ema.shared.steps.ReportConfig;
import com.ema.workerservice.exceptions.StepFailedException;
import com.ema.workerservice.execution.repositories.WorkflowExecutionRepository;
import com.ema.workerservice.files.entities.FileMetadata;
import com.ema.workerservice.files.repositories.FileMetadataRepository;
import com.ema.workerservice.steps.StepInputResolver;
import com.ema.workerservice.steps.csv.ReportBuilder;
import com.ema.workerservice.steps.domain.StepContext;
import com.ema.workerservice.steps.storage.ObjectStorage;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.IOException;
import java.io.Reader;
import java.io.StringWriter;
import java.io.UncheckedIOException;
import java.util.Optional;
import java.util.UUID;

@Component
@RequiredArgsConstructor
public class GenerateReportStepHandler implements StepHandler {
    private final StepInputResolver stepInputResolver;
    private final ObjectStorage objectStorage;
    private final ReportBuilder reportBuilder;
    private final FileMetadataRepository fileMetadataRepository;
    private final WorkflowExecutionRepository workflowExecutionRepository;
    private final TransactionTemplate transactionTemplate;

    @Override
    public StepType type() {
        return StepType.GENERATE_REPORT;
    }

    @Override
    public void execute(StepContext context) {
        StringWriter stringWriter = new StringWriter();

        try (Reader reader = objectStorage.read(stepInputResolver.inputKeyFor(context))) {
            reportBuilder.build(reader, stringWriter, context.configAs(ReportConfig.class));
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to read input file for the report", e);
        }

        String reportKey = StepInputResolver.reportKey(context.executionId());

        objectStorage.write(reportKey, stringWriter.toString());

        transactionTemplate.executeWithoutResult(status -> {
            UUID ownerId = verifyInputFileExists(context.inputFileId()).getUserId();

            UUID reportFileId = fileMetadataRepository.upsertFile(
                ownerId, reportKey, "report.csv", "text/csv"
            );

            workflowExecutionRepository.setReportFile(
                context.executionId(), reportFileId
            );
        });
    }

    private FileMetadata verifyInputFileExists(UUID fileId) {
        Optional<FileMetadata> fileMetadata = fileId == null ? Optional.empty() : fileMetadataRepository.findFileById(fileId);

        if (fileMetadata.isEmpty()) {
            throw new StepFailedException(
                "The input file for this run could not be found",
                "STEP_INPUT_NOT_FOUND"
            );
        }

        return fileMetadata.get();
    }
}
