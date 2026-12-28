package io.github.kenkanike.meteor.api;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Turns on scheduled jobs: live-stream heartbeats and data clean-up. */
@Configuration
@EnableScheduling
public class SchedulingConfig {
}
