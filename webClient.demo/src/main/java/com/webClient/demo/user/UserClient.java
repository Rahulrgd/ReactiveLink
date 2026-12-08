package com.webClient.demo.user;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientRequestException;
import org.springframework.web.server.ResponseStatusException;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Calls user-service without blocking: every method returns a Mono or Flux,
 * and no thread waits while the HTTP call is in flight.
 */
@Component
public class UserClient {

    /** How many calls to user-service one batch request may have in flight at once. */
    static final int MAX_PARALLEL_CALLS = 8;

    private final WebClient http;

    public UserClient(WebClient userServiceClient) {
        this.http = userServiceClient;
    }

    public Mono<User> get(Integer id) {
        return http.get().uri("/users/{id}", id)
                .retrieve()
                .onStatus(status -> status == HttpStatus.NOT_FOUND,
                        response -> Mono.error(new ResponseStatusException(HttpStatus.NOT_FOUND, "No user with id " + id)))
                .bodyToMono(User.class)
                .onErrorMap(WebClientRequestException.class, UserClient::unreachable);
    }

    public Flux<User> all() {
        return http.get().uri("/users")
                .retrieve()
                .bodyToFlux(User.class)
                .onErrorMap(WebClientRequestException.class, UserClient::unreachable);
    }

    public Mono<User> add(NewUser user) {
        return http.post().uri("/users")
                .bodyValue(user)
                .retrieve()
                .bodyToMono(User.class)
                .onErrorMap(WebClientRequestException.class, UserClient::unreachable);
    }

    /**
     * Many users at once: up to MAX_PARALLEL_CALLS calls run at the same time,
     * results come back in the order of the ids, and missing users are skipped.
     */
    public Flux<User> many(List<Integer> ids) {
        return Flux.fromIterable(ids)
                .flatMapSequential(id -> get(id).onErrorResume(UserClient::isNotFound, e -> Mono.empty()),
                        MAX_PARALLEL_CALLS);
    }

    private static boolean isNotFound(Throwable e) {
        return e instanceof ResponseStatusException r && r.getStatusCode() == HttpStatus.NOT_FOUND;
    }

    /** Connection refused or no answer in time: our upstream failed, so 502, not 500. */
    private static ResponseStatusException unreachable(WebClientRequestException e) {
        return new ResponseStatusException(HttpStatus.BAD_GATEWAY, "user-service did not answer", e);
    }
}
