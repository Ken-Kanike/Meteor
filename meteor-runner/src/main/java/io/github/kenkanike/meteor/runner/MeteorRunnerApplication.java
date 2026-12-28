package io.github.kenkanike.meteor.runner;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Entry point of the Meteor runner, which generates load from the user's own machine.
 */
@SpringBootApplication
public class MeteorRunnerApplication {

    public static void main(String[] args) {
        SpringApplication.run(MeteorRunnerApplication.class, args);
    }
}
