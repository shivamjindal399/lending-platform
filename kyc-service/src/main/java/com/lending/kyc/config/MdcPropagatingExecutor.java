package com.lending.kyc.config;

import com.lending.common.web.RequestIds;
import java.util.Map;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import org.slf4j.MDC;

/**
 * Runs tasks on another thread but keeps the caller's logging context (X-Request-Id),
 * so background KYC logs still correlate with the request that started them.
 */
public class MdcPropagatingExecutor implements Executor, AutoCloseable {

    private final ExecutorService delegate;

    public MdcPropagatingExecutor(ExecutorService delegate) {
        this.delegate = delegate;
    }

    @Override
    public void execute(Runnable task) {
        Map<String, String> context = MDC.getCopyOfContextMap();
        delegate.execute(() -> {
            if (context != null) {
                MDC.setContextMap(context);
            }
            try {
                task.run();
            } finally {
                MDC.remove(RequestIds.MDC_KEY);
            }
        });
    }

    @Override
    public void close() {
        delegate.close();
    }
}
