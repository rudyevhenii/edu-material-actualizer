package dev.rudyevhenii.edu_material_actualizer.metrics;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.ThreadPoolExecutor;

@Component
public class ExecutorPoolMetrics {

    public ExecutorPoolMetrics(MeterRegistry registry,
            @Qualifier("systemOneExecutor") ExecutorService systemOneExecutor,
            @Qualifier("llmExecutor") ExecutorService llmExecutor) {
        registerPool(registry, "system_one", requireThreadPool(systemOneExecutor, "systemOneExecutor"));
        registerPool(registry, "llm", requireThreadPool(llmExecutor, "llmExecutor"));
    }

    private static ThreadPoolExecutor requireThreadPool(ExecutorService executor, String beanName) {
        if (executor instanceof ThreadPoolExecutor pool) {
            return pool;
        }
        throw new IllegalStateException(
                "Expected " + beanName + " to be backed by ThreadPoolExecutor, but got "
                        + executor.getClass().getName()
        );
    }

    private static void registerPool(MeterRegistry registry, String poolName, ThreadPoolExecutor pool) {
        Gauge.builder("app.executor.pool.active.threads", pool, ThreadPoolExecutor::getActiveCount)
                .tag("pool", poolName)
                .description("Number of currently active threads in the executor pool")
                .register(registry);

        Gauge.builder("app.executor.pool.queued.tasks", pool, executor -> executor.getQueue().size())
                .tag("pool", poolName)
                .description("Number of tasks waiting in the executor queue")
                .register(registry);

        Gauge.builder("app.executor.pool.size", pool, ThreadPoolExecutor::getPoolSize)
                .tag("pool", poolName)
                .description("Current number of threads in the executor pool")
                .register(registry);

        Gauge.builder("app.executor.pool.max.size", pool, ThreadPoolExecutor::getMaximumPoolSize)
                .tag("pool", poolName)
                .description("Configured maximum number of threads in the executor pool")
                .register(registry);
    }
}
