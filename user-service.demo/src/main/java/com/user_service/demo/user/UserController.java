package com.user_service.demo.user;

import java.time.Duration;
import java.util.List;

import jakarta.validation.Valid;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * A plain, blocking Spring MVC + JPA service. It is the "other team's service"
 * that the reactive client calls.
 */
@RestController
@RequestMapping("/users")
public class UserController {

    private final UserRepository repository;
    private final Duration simulatedLatency;

    public UserController(UserRepository repository, @Value("${app.simulated-latency}") Duration simulatedLatency) {
        this.repository = repository;
        this.simulatedLatency = simulatedLatency;
    }

    @GetMapping
    public List<User> all() {
        return repository.findAll();
    }

    @GetMapping("/{id}")
    public User one(@PathVariable Integer id) throws InterruptedException {
        if (!simulatedLatency.isZero()) {
            Thread.sleep(simulatedLatency);
        }
        // 404 instead of an empty User: the caller must be able to tell "missing" from "found".
        return repository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No user with id " + id));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public User add(@Valid @RequestBody NewUser request) {
        return repository.save(new User(request.firstName(), request.lastName(), request.age()));
    }
}
