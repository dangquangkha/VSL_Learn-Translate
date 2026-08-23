package com.vsl.quality.worker;

import com.vsl.collection.event.ClipUploadCompletedEvent;
import com.vsl.quality.service.QualityService;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.Objects;

@Component
public final class QualityJobCoordinator {

    private final QualityService service;
    private final QualityJobDispatcher dispatcher;

    public QualityJobCoordinator(QualityService service, QualityJobDispatcher dispatcher) {
        this.service = Objects.requireNonNull(service);
        this.dispatcher = Objects.requireNonNull(dispatcher);
    }

    // EARS[FR-008, NFR-005]: Persist the job with the clip, dispatch only after commit.
    @TransactionalEventListener(phase = TransactionPhase.BEFORE_COMMIT)
    public void onClipUploadCompleted(ClipUploadCompletedEvent event) {
        QualityService.JobCreation creation = service.createJobIfAbsent(event.clipId());
        if (creation.created()) {
            if (!TransactionSynchronizationManager.isSynchronizationActive()) {
                throw new IllegalStateException("Quality job creation requires transaction synchronization");
            }
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    dispatcher.dispatch(creation.jobId());
                }
            });
        }
    }
}
