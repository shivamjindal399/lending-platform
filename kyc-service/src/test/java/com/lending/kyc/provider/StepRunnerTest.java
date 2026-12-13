package com.lending.kyc.provider;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import com.lending.kyc.request.KycRequestRepository;
import com.lending.kyc.request.KycRequestStep;
import com.lending.kyc.request.KycRequestStepRepository;
import java.time.Clock;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class StepRunnerTest {

    private final KycRequestStepRepository steps = mock(KycRequestStepRepository.class);
    private final StepRunner runner = new StepRunner(steps, mock(KycRequestRepository.class), Clock.systemUTC());
    private final KycSettings settings = new KycSettings("CKYC", "CERSAI", 0.85, 3, 1);

    @Test
    void transientFailureIsRetriedUntilSuccess() {
        AtomicInteger calls = new AtomicInteger();

        String result = runner.runWithRetry("r1", "SEARCH", settings, () -> {
            if (calls.incrementAndGet() < 3) {
                throw new ProviderException("REGISTRY_ERROR", "503", true);
            }
            return "ok";
        });

        assertThat(result).isEqualTo("ok");
        assertThat(calls).hasValue(3);
        ArgumentCaptor<KycRequestStep> saved = ArgumentCaptor.forClass(KycRequestStep.class);
        verify(steps, times(3)).save(saved.capture());
        assertThat(saved.getAllValues()).extracting(KycRequestStep::getStatus)
                .containsExactly("FAILED", "FAILED", "SUCCEEDED");
    }

    @Test
    void givesUpAfterMaxAttempts() {
        AtomicInteger calls = new AtomicInteger();

        assertThatThrownBy(() -> runner.runWithRetry("r1", "SEARCH", settings, () -> {
            calls.incrementAndGet();
            throw new ProviderException("REGISTRY_TIMEOUT", "timeout", true);
        })).isInstanceOf(ProviderException.class);

        assertThat(calls).hasValue(3);
    }

    @Test
    void permanentFailureIsNotRetried() {
        AtomicInteger calls = new AtomicInteger();

        assertThatThrownBy(() -> runner.runWithRetry("r1", "SEARCH", settings, () -> {
            calls.incrementAndGet();
            throw new ProviderException("REGISTRY_REJECTED_REQUEST", "400", false);
        })).isInstanceOf(ProviderException.class);

        assertThat(calls).hasValue(1);
        verify(steps, times(1)).save(any());
    }
}
