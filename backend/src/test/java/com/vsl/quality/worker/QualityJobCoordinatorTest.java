package com.vsl.quality.worker;

import com.vsl.collection.event.ClipUploadCompletedEvent;
import com.vsl.quality.service.QualityService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.UUID;

import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class QualityJobCoordinatorTest {

    @Mock
    private QualityService service;
    @Mock
    private QualityJobDispatcher dispatcher;

    @BeforeEach
    void initializeTransactionSynchronization() {
        TransactionSynchronizationManager.initSynchronization();
    }

    @AfterEach
    void clearTransactionSynchronization() {
        TransactionSynchronizationManager.clearSynchronization();
    }

    @Test
    void dispatchesNewlyCreatedJobAfterClipUploadCompletes() {
        UUID jobId = UUID.randomUUID();
        when(service.createJobIfAbsent(101L))
                .thenReturn(new QualityService.JobCreation(jobId, true));
        QualityJobCoordinator coordinator = new QualityJobCoordinator(service, dispatcher);

        coordinator.onClipUploadCompleted(new ClipUploadCompletedEvent(101L));

        verify(dispatcher, never()).dispatch(jobId);
        TransactionSynchronization synchronization = TransactionSynchronizationManager
                .getSynchronizations().getFirst();
        synchronization.afterCommit();
        verify(dispatcher).dispatch(jobId);
    }

    @Test
    void duplicateEventDoesNotDispatchExistingNonTerminalJobAgain() {
        UUID jobId = UUID.randomUUID();
        when(service.createJobIfAbsent(101L))
                .thenReturn(new QualityService.JobCreation(jobId, false));
        QualityJobCoordinator coordinator = new QualityJobCoordinator(service, dispatcher);

        coordinator.onClipUploadCompleted(new ClipUploadCompletedEvent(101L));

        verify(dispatcher, never()).dispatch(jobId);
        org.assertj.core.api.Assertions.assertThat(
                TransactionSynchronizationManager.getSynchronizations()).isEmpty();
    }
}
