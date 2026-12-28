package io.github.kenkanike.meteor.demo;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * A small shop api to point Meteor at while learning. It behaves like a real service with a small database pool:
 * fast at first, slower once too many requests arrive together, and failing at checkout under heavy load.
 */
@SpringBootApplication
public class DemoTargetApplication {

    public static void main(String[] args) {
        SpringApplication.run(DemoTargetApplication.class, args);
    }
}
