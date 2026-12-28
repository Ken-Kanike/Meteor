package io.github.kenkanike.meteor.api.target;

/** Ways to prove ownership of a host. */
public enum VerificationMethod {
    /** A TXT record at {@code _meteor-challenge.<host>}. */
    DNS,
    /** A file at {@code https://<host>/.well-known/meteor-challenge.txt}. */
    FILE
}
