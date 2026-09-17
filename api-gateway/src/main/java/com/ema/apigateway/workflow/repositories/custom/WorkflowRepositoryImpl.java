package com.ema.apigateway.workflow.repositories.custom;

import com.ema.apigateway.exceptions.ApiException;
import com.ema.apigateway.exceptions.DatabaseException;
import com.ema.apigateway.exceptions.NotFoundException;
import com.ema.apigateway.workflow.entities.Workflow;
import com.ema.apigateway.workflow.repositories.interfaces.WorkflowRepositoryCustom;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;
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
    public Workflow findWorkflowById(UUID workflowId) {
        try {
            return entityManager.find(Workflow.class, workflowId);
        } catch (Exception e) {
            throw new DatabaseException(
                "An error occurred whilst retrieving a workflow by ID",
                "ERROR_FETCHING_WORKFLOW",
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
    public void deleteWorkflow(UUID workflowId, UUID userId) {
        try {
            int deleted = entityManager.createQuery(
                "DELETE FROM Workflow workflow WHERE workflow.id = :workflowId AND workflow.userId = :userId"
            ).setParameter("workflowId", workflowId)
             .setParameter("userId", userId)
             .executeUpdate();

            if (deleted == 1) {
                return;
            }

            throw new NotFoundException(
                "Workflow not found or you do not have permission to delete it",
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
    public Workflow updateWorkflow(Workflow workflow, UUID workflowId, UUID userId) {

    }
}
