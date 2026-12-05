package com.ema.apigateway.workflow.repositories.interfaces;

import com.ema.apigateway.workflow.entities.WorkflowStep;
import jakarta.validation.constraints.NotNull;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Custom repository interface for WorkflowStep entity.
 */
public interface WorkflowStepRepositoryCustom {
    /**
     * Creates multiple WorkflowStep entities in the database.
     * @param workflowSteps List of WorkflowStep entities to be created.
     * @return The number of WorkflowStep entities successfully created.
     */
    int createMany(List<WorkflowStep> workflowSteps);

    /**
     * Finds a WorkflowStep by its ID.
     * @param workflowId The UUID of the WorkflowStep to be retrieved.
     * @return The WorkflowStep entity if found, or null if not found.
     */
    Optional<WorkflowStep> findWorkflowStepById(@NotNull UUID workflowId);

    /**
     * Finds the active (not archived) WorkflowStep entities of a specific Workflow ID with pagination.
     * @param workflowId The UUID of the Workflow whose steps are to be retrieved.
     * @param pageable Pageable object for pagination and sorting.
     * @return List of paginated WorkflowStep entities associated with the specified Workflow ID.
     */
    Page<WorkflowStep> listWorkflowStepsForWorkflow(@NotNull UUID workflowId, @NotNull Pageable pageable);

    /**
     * Finds all active (not archived) WorkflowStep entities of a specific Workflow ID without pagination.
     * @param workflowId The UUID of the Workflow whose steps are to be retrieved.
     * @return List of all WorkflowStep entities associated with the specified Workflow ID.
     */
    List<WorkflowStep> listWorkflowStepsForWorkflow(@NotNull UUID workflowId);

    /**
     * Finds WorkflowStep entities by their IDs, including archived ones.
     */
    List<WorkflowStep> findWorkflowStepsByIds(Collection<UUID> stepIds);

    /**
     * Archives the given WorkflowStep entities, so they no longer belong to their workflow's active steps.
     * @return The number of WorkflowStep entities archived.
     */
    int archiveWorkflowSteps(Collection<UUID> stepIds, @NotNull Instant archivedAt);

    /**
     * Updates multiple WorkflowStep entities in the database.
     * @param updatedWorkflowSteps List of WorkflowStep entities to be updated.
     * @param workflowId The UUID of the Workflow to which the steps belong.
     * @return The list of updated WorkflowStep entities.
     */
    List<WorkflowStep> updateMany(List<WorkflowStep> updatedWorkflowSteps, @NotNull UUID workflowId);

    /**
     * Checks if any active (not archived) WorkflowStep exists for a given Workflow ID.
     * @param workflowId The UUID of the Workflow to check for existing steps.
     * @return True if at least one WorkflowStep exists for the specified Workflow ID, false otherwise.
     */
    boolean workflowStepExists(@NotNull UUID workflowId);

    /**
     * Deletes all WorkflowStep entities associated with a specific Workflow ID.
     * @param workflowId The UUID of the Workflow whose steps are to be deleted.
     */
    void deleteWorkflowStepsForWorkflow(@NotNull UUID workflowId);
}
