package io.github.kenkanike.meteor.api;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Entry point of the Meteor api, the hosted control plane.
 */
@SpringBootApplication
public class MeteorApiApplication {

    public static void main(String[] args) {
        SpringApplication.run(MeteorApiApplication.class, args);
    }
}
