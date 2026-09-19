package com.ema.apigateway.workflow.repositories.custom;

import com.ema.apigateway.exceptions.ApiException;
import com.ema.apigateway.exceptions.ConflictException;
import com.ema.apigateway.exceptions.DatabaseException;
import com.ema.apigateway.exceptions.ForbiddenException;
import com.ema.apigateway.exceptions.NotFoundException;
import com.ema.apigateway.workflow.entities.Workflow;
import com.ema.apigateway.workflow.repositories.interfaces.WorkflowRepositoryCustom;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@Repository
@Transactional
public class WorkflowRepositoryImpl implements WorkflowRepositoryCustom {
    @PersistenceContext
    private EntityManager entityManager;

    @Override
    public Workflow create(Workflow workflow) {
        try {
            entityManager.persist(workflow);
            entityManager.flush();
            return workflow;
        } catch (Exception e) {
            throw new DatabaseException(
                "An error occurred whilst creating a workflow",
                "WORKFLOW_CREATION_ERROR",
                e
            );
        }
    }

    @Override
    public Workflow findWorkflowById(UUID workflowId, UUID userId) {
        try {
            Workflow workflow = entityManager.find(Workflow.class, workflowId);

            if (workflow == null) {
                throw new NotFoundException(
                    "No workflow found with the provided ID",
                    "WORKFLOW_NOT_FOUND",
                    Map.of("workflowId", workflowId.toString())
                );
            }

            if (!workflow.getUserId().equals(userId)) {
                throw new ForbiddenException(
                    "User is not permitted to access this workflow",
                    "ACCESS_DENIED",
                    Map.of(
                        "workflowId", workflowId.toString(),
                        "userId", userId.toString()
                    )
                );
            }

            return workflow;
        } catch (ApiException e) {
            throw e;
        } catch (Exception e) {
            throw new DatabaseException(
                "An error occurred whilst retrieving a workflow by ID",
                "ERROR_FETCHING_WORKFLOW",
                Map.of(
                    "workflowId", workflowId.toString(),
                    "userId", userId.toString()
                ),
                e
            );
        }
    }

    @Override
    public List<Workflow> listWorkflowsForUser(UUID userId, Pageable pagination) {
        try {
            return entityManager.createQuery(
                "SELECT workflow FROM Workflow workflow WHERE workflow.userId = :userId", Workflow.class
            ).setParameter("userId", userId)
             .setFirstResult((int) pagination.getOffset())
             .setMaxResults(pagination.getPageSize())
             .getResultList();
        } catch (Exception e) {
            throw new DatabaseException(
                "An error occurred whilst listing workflows for a user",
                "ERROR_FETCHING_WORKFLOWS",
                e
            );
        }
    }

    @Override
    @Transactional
    public void deleteWorkflow(UUID workflowId, UUID userId) {
        try {
            int deleted = entityManager.createQuery(
                "DELETE FROM Workflow workflow WHERE workflow.id = :workflowId AND workflow.userId = :userId"
            ).setParameter("workflowId", workflowId)
             .setParameter("userId", userId)
             .executeUpdate();

            if (deleted == 1) return;

            // If no rows were deleted, check if the workflow exists but belongs to another user

            boolean exists = entityManager.createQuery(
                "SELECT COUNT(w) > 0 FROM Workflow w WHERE w.id = :workflowId",
                Boolean.class
            ).setParameter("workflowId", workflowId)
             .getSingleResult();

            if (exists) {
                throw new ForbiddenException(
                    "User is not permitted to delete this workflow",
                    "WORKFLOW_DELETE_FORBIDDEN"
                );
            }

            throw new NotFoundException(
                "No workflow found with the provided ID",
                "WORKFLOW_NOT_FOUND"
            );
        } catch (ApiException e) {
            throw e;
        } catch (Exception e) {
            throw new DatabaseException(
                "An error occurred whilst deleting a workflow",
                "WORKFLOW_DELETION_ERROR",
                Map.of(
                    "workflowId", workflowId.toString(),
                    "userId", userId.toString()
                ),
                e
            );
        }
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW) // TODO: Determine if this is needed
    public Workflow updateWorkflow(Workflow workflow, UUID workflowId, UUID userId) {
        try {
            int updated = entityManager.createQuery(
                "UPDATE Workflow workflow " +
                    "SET workflow.name = :name, workflow.version = workflow.version + 1 " +
                    "WHERE workflow.id = :workflowId " +
                    "AND workflow.userId = :userId " +
                    "AND workflow.version = :version"
            ).setParameter("name", workflow.getName())
             .setParameter("workflowId", workflowId)
             .setParameter("userId", userId)
             .setParameter("version", workflow.getVersion())
             .executeUpdate();

            if (updated == 1) {
                return entityManager.find(Workflow.class, workflowId);
            }

            Workflow existingWorkflow = entityManager.find(Workflow.class, workflowId);

            if (existingWorkflow == null) {
                throw new NotFoundException(
                    "No workflow found with the provided ID",
                    "WORKFLOW_NOT_FOUND"
                );
            }

            if (!existingWorkflow.getUserId().equals(userId)) {
                throw new ForbiddenException(
                    "You cannot update this workflow",
                    "WORKFLOW_UPDATE_FORBIDDEN"
                );
            }

            throw new ConflictException(
                "Workflow version conflict. Refresh and try again",
                "WORKFLOW_VERSION_CONFLICT"
            );
        } catch (ApiException e) {
            throw e;
        } catch (Exception e) {
            throw new DatabaseException(
                "An error occurred whilst updating a workflow",
                "WORKFLOW_UPDATE_ERROR",
                Map.of(
                    "workflowId", workflowId.toString(),
                    "userId", userId.toString()
                ),
                e
            );
        }
    }
}
