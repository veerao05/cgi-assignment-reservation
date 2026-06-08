package com.cgi.reservation.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Turns on Spring's scheduling support so {@code @Scheduled} jobs run — currently the
 * bank-transfer auto-cancel sweep in
 *
 * Kept as its own config (rather than annotating the main class) so test slices can opt
 * out of starting the scheduler.
 */
@Configuration
@EnableScheduling
public class SchedulingConfig {
}
