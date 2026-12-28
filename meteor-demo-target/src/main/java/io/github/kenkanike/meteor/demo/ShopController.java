package io.github.kenkanike.meteor.demo;

import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * The demo shop. {@code /products} is served from memory and stays fast; product details and checkout go through
 * the small pool, so they slow down first; checkout also fails once the queue for the pool gets long.
 */
@RestController
public class ShopController {

    private static final List<Map<String, Object>> PRODUCTS = IntStream.rangeClosed(1, 50)
            .mapToObj(i -> Map.<String, Object>of("id", i, "name", "Product " + i, "price", 5 + i))
            .toList();

    private final SlowPool pool;
    private final String challenge;
    private final int checkoutQueueLimit;

    public ShopController(SlowPool pool, @Value("${demo.challenge:}") String challenge,
                          @Value("${demo.checkout-queue-limit:20}") int checkoutQueueLimit) {
        this.pool = pool;
        this.challenge = challenge;
        this.checkoutQueueLimit = checkoutQueueLimit;
    }

    @GetMapping("/products")
    public List<Map<String, Object>> products() {
        return PRODUCTS;
    }

    @GetMapping("/products/{id}")
    public ResponseEntity<Map<String, Object>> product(@PathVariable int id) {
        if (id < 1 || id > PRODUCTS.size()) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(pool.query(() -> PRODUCTS.get(id - 1)));
    }

    @PostMapping("/checkout")
    public ResponseEntity<Map<String, Object>> checkout(@RequestBody(required = false) Map<String, Object> order) {
        if (pool.waiting() > checkoutQueueLimit) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(Map.of("error", "too busy, try again"));
        }
        return ResponseEntity.ok(pool.query(() -> Map.of("status", "ordered")));
    }

    /**
     * Serves the ownership proof for Meteor's file check. Set DEMO_CHALLENGE to the value Meteor shows you.
     *
     * @return the challenge, or 404 when none is set
     */
    @GetMapping(path = "/.well-known/meteor-challenge.txt", produces = MediaType.TEXT_PLAIN_VALUE)
    public ResponseEntity<String> challenge() {
        return challenge.isBlank() ? ResponseEntity.notFound().build() : ResponseEntity.ok(challenge + "\n");
    }

    @ExceptionHandler(SlowPool.PoolTimeoutException.class)
    ResponseEntity<Map<String, Object>> timeout(SlowPool.PoolTimeoutException e) {
        return ResponseEntity.status(HttpStatus.GATEWAY_TIMEOUT).body(Map.of("error", e.getMessage()));
    }
}
