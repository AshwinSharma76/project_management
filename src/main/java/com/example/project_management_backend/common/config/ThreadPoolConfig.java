package com.example.project_management_backend.common.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

/**
 * Threads for work that nobody waits for. Every pool has a fixed size and a limited queue, so that a busy hour cannot
 * use up the memory. Requests have their own threads, see server.tomcat.* in application.properties.
 */
@Configuration
public class ThreadPoolConfig {

    /** Time to finish running work when the application stops. */
    private static final int STOP_SECONDS = 10;

    /** Notification emails, one after the other. They wait in the database, so nothing is lost in this queue. */
    @Bean
    ThreadPoolTaskExecutor emailExecutor() {
        return pool("email-", 1, 10);
    }

    /** OTP emails of forgotten passwords. Separate, because somebody waits for them. */
    @Bean
    ThreadPoolTaskExecutor otpExecutor(@Value("${app.threads.otp}") int threads,
            @Value("${app.threads.otp-queue}") int queue) {
        return pool("otp-", threads, queue);
    }

    private static ThreadPoolTaskExecutor pool(String name, int threads, int queue) {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setThreadNamePrefix(name);
        executor.setCorePoolSize(threads);
        executor.setMaxPoolSize(threads);
        executor.setQueueCapacity(queue);
        executor.setAllowCoreThreadTimeOut(true);
        executor.setDaemon(true);
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(STOP_SECONDS);
        return executor;
    }
}
