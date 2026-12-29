package com.sitarabeads.backend.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.Executor;

@Configuration
@EnableAsync
public class AsyncConfig {

    @Value("${app.bulk-import.worker-threads:4}")
    private int workerThreads;

    @Bean(name = "bulkImportExecutor")
    public Executor bulkImportExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(Math.max(2, workerThreads));
        executor.setMaxPoolSize(Math.max(4, workerThreads * 2));
        executor.setQueueCapacity(50);
        executor.setThreadNamePrefix("bulk-import-");
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(60);
        executor.initialize();
        return executor;
    }
}
