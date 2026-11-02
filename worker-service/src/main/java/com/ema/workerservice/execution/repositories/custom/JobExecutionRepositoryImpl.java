package com.ema.workerservice.execution.repositories.custom;


import com.ema.shared.execution.JobExecutionStatus;
import com.ema.workerservice.execution.repositories.interfaces.JobExecutionRepositoryCustom;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.PersistenceException;
import org.springframework.stereotype.Repository;
import org.springframework.validation.annotation.Validated;

import java.util.UUID;

@Repository
@Validated
public class JobExecutionRepositoryImpl implements JobExecutionRepositoryCustom {

    @PersistenceContext
    private EntityManager entityManager;

    @Override
    public void updateJobExecutionStatus(UUID jobExecutionId, JobExecutionStatus status) {
        try {
            entityManager.createQuery(
                "UPDATE JobExecution je SET je.status = :status WHERE je.id = :jobExecutionId"
            ).setParameter("status", status)
                .setParameter("jobExecutionId", jobExecutionId)
                .executeUpdate();
        } catch (PersistenceException e) {
            throw new RuntimeException(
                "An error occurred whilst updating the job execution status",
                e
            );
        }
    }
}
