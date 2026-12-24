package com.jobtracker.jobapplication;

import com.jobtracker.common.ResourceNotFoundException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class JobApplicationService {

    // Id breaks ties, so paging is stable when several applications share a date.
    private static final Sort NEWEST_FIRST = Sort.by(Sort.Order.desc("appliedOn"), Sort.Order.desc("id"));

    private final JobApplicationRepository repository;

    public JobApplicationService(JobApplicationRepository repository) {
        this.repository = repository;
    }

    @Transactional
    public JobApplicationResponse create(Long ownerId, JobApplicationRequest request) {
        return JobApplicationResponse.from(repository.save(new JobApplication(ownerId, request)));
    }

    public PageResponse<JobApplicationResponse> list(Long ownerId, ApplicationStatus status, int page, int size) {
        Pageable pageable = PageRequest.of(page, size, NEWEST_FIRST);
        var applications = status == null
                ? repository.findByOwnerId(ownerId, pageable)
                : repository.findByOwnerIdAndStatus(ownerId, status, pageable);
        return PageResponse.from(applications.map(JobApplicationResponse::from));
    }

    public JobApplicationResponse get(Long ownerId, Long id) {
        return JobApplicationResponse.from(findOwned(ownerId, id));
    }

    @Transactional
    public JobApplicationResponse update(Long ownerId, Long id, JobApplicationRequest request) {
        JobApplication application = findOwned(ownerId, id);
        // No save() call: Hibernate writes the change when the transaction commits.
        application.replaceWith(request);
        return JobApplicationResponse.from(application);
    }

    @Transactional
    public void delete(Long ownerId, Long id) {
        repository.delete(findOwned(ownerId, id));
    }

    /** Someone else's application is reported as missing, so ids cannot be probed. */
    private JobApplication findOwned(Long ownerId, Long id) {
        return repository.findByIdAndOwnerId(id, ownerId)
                .orElseThrow(() -> new ResourceNotFoundException("Job application " + id + " was not found"));
    }
}
