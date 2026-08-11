package com.avnagems.api.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Enables Spring's {@code @Scheduled} processing for the background jobs:
 * the pending-payment expiry sweep (LLD-7) and the payment reconciliation
 * polling jobs (LLD-8).
 */
@Configuration
@EnableScheduling
public class SchedulingConfig {
}
