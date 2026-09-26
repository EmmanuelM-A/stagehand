package com.ema.apigateway.workflow.repositories.interfaces;

import com.ema.apigateway.exceptions.ConflictException;
import com.ema.apigateway.exceptions.DatabaseException;
import com.ema.apigateway.workflow.entities.Workflow;
import jakarta.validation.constraints.NotNull;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.Optional;
import java.util.UUID;

/**
 * Custom repository interface for Workflow entity.
 */
public interface WorkflowRepositoryCustom {
    /**
     * Creates a new workflow in the database.
     * @param workflow The workflow entity to be created.
     * @return The created workflow entity.
     * @throws DatabaseException If there is an error during the database operation.
     */
    Workflow create(@NotNull Workflow workflow);

    /**
     * Finds a workflow by its ID.
     * @param workflowId The UUID of the workflow to be retrieved.
     * @return The workflow entity if found, or null if not found.
     * @throws DatabaseException If there is an error during the database operation.
     */
    Optional<Workflow> findWorkflowById(@NotNull UUID workflowId);

    /**
     * Lists workflows for a specific user with pagination support.
     * @param userId The UUID of the user whose workflows are to be listed.
     * @param pageable The pagination information.
     * @return A list of paginated workflows belonging to the specified user.
     * @throws DatabaseException If there is an error during the database operation.
     */
    Page<Workflow> listWorkflowsForUser(@NotNull UUID userId, @NotNull Pageable pageable);

    /**
     * Deletes a workflow by its ID.
     * @param workflowId The UUID of the workflow to be deleted.
     * @return true if the workflow was successfully deleted, false otherwise.
     * @throws DatabaseException If there is an error during the database operation.
     */
    @NotNull
    boolean deleteWorkflowById(@NotNull UUID workflowId);

    /**
     * Updates an existing workflow in the database. Only handles workflow updates and version checks;
     * does not handle user ownership or workflow existence.
     *
     * @param workflow The workflow entity with updated information.
     * @return The updated workflow entity.
     * @throws DatabaseException If there is an error during the database operation.
     * @throws ConflictException If there is any version conflicts.
     */
    Workflow updateWorkflow(@NotNull Workflow workflow, @NotNull UUID userId);

    /**
     * Checks if a workflow exists by its ID.
     * @param workflowId The UUID of the workflow to check.
     * @return true if the workflow exists, false otherwise.
     * @throws DatabaseException If there is an error during the database operation.
     */
    boolean workflowExists(@NotNull UUID workflowId);
}
