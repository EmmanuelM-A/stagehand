package com.ema.apigateway.execution.repositories;

import com.ema.apigateway.execution.entities.JobExecution;
import com.ema.shared.execution.JobExecutionStatus;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.annotation.Transactional;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

@SpringBootTest
@Transactional
@TestPropertySource(properties = {
        "spring.flyway.enabled=false",
        "spring.datasource.url=jdbc:h2:mem:testdb;DB_CLOSE_DELAY=-1",
        "spring.datasource.driverClassName=org.h2.Driver",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
class JobExecutionRepositoryTest {

    @Autowired
    private JobExecutionRepository jobExecutionRepository;

    private JobExecution newJob(UUID executionId, UUID stepId, JobExecutionStatus status, int attempts, Instant updatedAt) {
        try {
            Constructor<JobExecution> c = JobExecution.class.getDeclaredConstructor();
            c.setAccessible(true);
            JobExecution j = c.newInstance();
            setField(j, "executionId", executionId);
            setField(j, "stepId", stepId);
            j.setStatus(status);
            j.setAttemptCount(attempts);
            j.setFinishedAt(updatedAt);
            return j;
        } catch (Exception ex) {
            throw new RuntimeException(ex);
        }
    }

    private void setField(Object target, String fieldName, Object value) throws Exception {
        Field f = target.getClass().getDeclaredField(fieldName);
        f.setAccessible(true);
        f.set(target, value);
    }

    @Test
    void create_job_should_persist_and_assign_id() {
        JobExecution j = newJob(UUID.randomUUID(), UUID.randomUUID(), JobExecutionStatus.PENDING, 0, Instant.now());
        JobExecution saved = jobExecutionRepository.save(j);
        assertThat(saved.getId()).isNotNull();
        Optional<JobExecution> found = jobExecutionRepository.findById(saved.getId());
        assertThat(found).isPresent();
        assertThat(found.get().getStatus()).isEqualTo(JobExecutionStatus.PENDING);
    }

    @Test
    void get_job_by_id_should_return_job() {
        JobExecution j = newJob(UUID.randomUUID(), UUID.randomUUID(), JobExecutionStatus.RUNNING, 1, Instant.now());
        JobExecution saved = jobExecutionRepository.save(j);
        Optional<JobExecution> found = jobExecutionRepository.findById(saved.getId());
        assertThat(found).isPresent();
        assertThat(found.get().getAttemptCount()).isEqualTo(1);
    }

    @Test
    void update_job_should_change_status_and_attempts() {
        JobExecution j = newJob(UUID.randomUUID(), UUID.randomUUID(), JobExecutionStatus.RUNNING, 0, Instant.now());
        JobExecution saved = jobExecutionRepository.save(j);

        saved.setStatus(JobExecutionStatus.FAILED);
        saved.setAttemptCount(2);
        jobExecutionRepository.saveAndFlush(saved);

        JobExecution updated = jobExecutionRepository.findById(saved.getId()).orElseThrow();
        assertThat(updated.getStatus()).isEqualTo(JobExecutionStatus.FAILED);
        assertThat(updated.getAttemptCount()).isEqualTo(2);
    }

    @Test
    void delete_job_should_remove() {
        JobExecution j = newJob(UUID.randomUUID(), UUID.randomUUID(), JobExecutionStatus.RUNNING, 0, Instant.now());
        JobExecution saved = jobExecutionRepository.save(j);
        UUID id = saved.getId();

        jobExecutionRepository.deleteById(id);
        assertThat(jobExecutionRepository.findById(id)).isEmpty();
    }

    @Test
    void create_job_with_null_execution_id_should_throw_data_integrity_violation() {
        JobExecution j = newJob(null, UUID.randomUUID(), JobExecutionStatus.RUNNING, 0, Instant.now());
        assertThrows(DataIntegrityViolationException.class, () -> jobExecutionRepository.saveAndFlush(j));
    }

    @Test
    void find_by_id_should_return_empty_for_non_existing_ids() {
        assertThat(jobExecutionRepository.findById(UUID.randomUUID())).isEmpty();
    }

    @Test
    void create_job_with_null_updated_at_should_throw_data_integrity_violation() {
        JobExecution j = newJob(UUID.randomUUID(), UUID.randomUUID(), JobExecutionStatus.RUNNING, 0, null);
        assertThrows(DataIntegrityViolationException.class, () -> jobExecutionRepository.saveAndFlush(j));
    }
}
