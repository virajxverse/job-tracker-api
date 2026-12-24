package com.jobtracker.jobapplication;

import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

/** Every lookup takes the owner id, so one user can never reach another user's rows. */
public interface JobApplicationRepository extends JpaRepository<JobApplication, Long> {

    Optional<JobApplication> findByIdAndOwnerId(Long id, Long ownerId);

    Page<JobApplication> findByOwnerId(Long ownerId, Pageable pageable);

    Page<JobApplication> findByOwnerIdAndStatus(Long ownerId, ApplicationStatus status, Pageable pageable);
}
