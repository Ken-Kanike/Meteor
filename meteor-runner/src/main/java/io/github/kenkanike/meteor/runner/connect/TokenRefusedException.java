package io.github.kenkanike.meteor.runner.connect;

import java.io.IOException;

/**
 * The api doesn't know this runner's token, such as after the runner was revoked. Trying again can't help.
 */
public class TokenRefusedException extends IOException {

    public TokenRefusedException() {
        super("the api refused this runner's token; pair the runner again");
    }
}
