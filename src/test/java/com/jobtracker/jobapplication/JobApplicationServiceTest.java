package com.jobtracker.jobapplication;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.jobtracker.common.ResourceNotFoundException;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

@ExtendWith(MockitoExtension.class)
class JobApplicationServiceTest {

    private static final Long OWNER = 1L;
    private static final Pageable NEWEST_FIRST =
            PageRequest.of(0, 20, Sort.by(Sort.Order.desc("appliedOn"), Sort.Order.desc("id")));

    @Mock
    private JobApplicationRepository repository;

    @InjectMocks
    private JobApplicationService service;

    @Test
    void createSavesTheApplicationForTheCaller() {
        when(repository.save(any(JobApplication.class))).thenAnswer(invocation -> invocation.getArgument(0));

        JobApplicationResponse response = service.create(OWNER, request("Acme", ApplicationStatus.APPLIED));

        ArgumentCaptor<JobApplication> saved = ArgumentCaptor.forClass(JobApplication.class);
        verify(repository).save(saved.capture());
        assertThat(saved.getValue().getOwnerId()).isEqualTo(OWNER);
        assertThat(response.company()).isEqualTo("Acme");
        assertThat(response.createdAt()).isNotNull().isEqualTo(response.updatedAt());
    }

    @Test
    void listReturnsNewestFirst() {
        when(repository.findByOwnerId(OWNER, NEWEST_FIRST))
                .thenReturn(new PageImpl<>(List.of(existing("Acme")), NEWEST_FIRST, 1));

        PageResponse<JobApplicationResponse> page = service.list(OWNER, null, 0, 20);

        assertThat(page.items()).extracting(JobApplicationResponse::company).containsExactly("Acme");
        assertThat(page.totalItems()).isEqualTo(1);
    }

    @Test
    void listFiltersByStatusWhenOneIsGiven() {
        when(repository.findByOwnerIdAndStatus(OWNER, ApplicationStatus.OFFER, NEWEST_FIRST))
                .thenReturn(new PageImpl<>(List.of(), NEWEST_FIRST, 0));

        assertThat(service.list(OWNER, ApplicationStatus.OFFER, 0, 20).items()).isEmpty();

        verify(repository, never()).findByOwnerId(eq(OWNER), any());
    }

    @Test
    void getFailsWhenTheCallerDoesNotOwnTheApplication() {
        when(repository.findByIdAndOwnerId(5L, OWNER)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.get(OWNER, 5L)).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void updateReplacesTheFields() {
        when(repository.findByIdAndOwnerId(5L, OWNER)).thenReturn(Optional.of(existing("Acme")));

        JobApplicationResponse response =
                service.update(OWNER, 5L, request("Globex", ApplicationStatus.INTERVIEWING));

        assertThat(response.company()).isEqualTo("Globex");
        assertThat(response.status()).isEqualTo(ApplicationStatus.INTERVIEWING);
    }

    @Test
    void updateFailsWhenTheCallerDoesNotOwnTheApplication() {
        when(repository.findByIdAndOwnerId(5L, OWNER)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.update(OWNER, 5L, request("Globex", ApplicationStatus.OFFER)))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void deleteRemovesAnOwnedApplication() {
        JobApplication application = existing("Acme");
        when(repository.findByIdAndOwnerId(5L, OWNER)).thenReturn(Optional.of(application));

        service.delete(OWNER, 5L);

        verify(repository).delete(application);
    }

    @Test
    void deleteFailsWhenTheCallerDoesNotOwnTheApplication() {
        when(repository.findByIdAndOwnerId(5L, OWNER)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.delete(OWNER, 5L)).isInstanceOf(ResourceNotFoundException.class);
        verify(repository, never()).delete(any(JobApplication.class));
    }

    private static JobApplication existing(String company) {
        return new JobApplication(OWNER, request(company, ApplicationStatus.APPLIED));
    }

    private static JobApplicationRequest request(String company, ApplicationStatus status) {
        return new JobApplicationRequest(company, "Backend Engineer", status, LocalDate.of(2026, 1, 15), null, null);
    }
}
