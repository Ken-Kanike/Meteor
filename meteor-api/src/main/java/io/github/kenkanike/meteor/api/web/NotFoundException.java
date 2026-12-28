package io.github.kenkanike.meteor.api.web;

/**
 * Thrown when something doesn't exist or doesn't belong to the caller. Both look the same from outside, so ids of
 * other users' things can't be probed.
 */
public class NotFoundException extends RuntimeException {

    public NotFoundException(String what) {
        super(what + " not found");
    }
}
