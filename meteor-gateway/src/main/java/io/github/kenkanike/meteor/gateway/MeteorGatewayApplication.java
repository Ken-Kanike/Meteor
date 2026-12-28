package io.github.kenkanike.meteor.gateway;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Front door for the local and Kubernetes stacks. The hosted service skips it to fit the free tier: there the web
 * host's rewrites send api calls straight to the api.
 */
@SpringBootApplication
public class MeteorGatewayApplication {

    public static void main(String[] args) {
        SpringApplication.run(MeteorGatewayApplication.class, args);
    }
}
