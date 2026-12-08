# ReactiveLink

Two Spring Boot apps that talk over HTTP:

- **`user-service.demo`** (port 8081): a plain Spring MVC + JPA service on MySQL. It plays the part of
  "another team's service": blocking, ordinary, and sometimes slow.
- **`webClient.demo`** (port 8080): a Spring WebFlux app on Netty that calls user-service with a
  non-blocking `WebClient`, including many calls in parallel.

I first wrote it in July 2024 while learning WebClient. In December 2026 I made the client app
actually reactive (below) and added tests.

## What the first version got wrong

1. **It wasn't reactive.** The client app had both `spring-boot-starter-web` and
   `spring-boot-starter-webflux`. With both, Spring Boot starts Tomcat and Spring MVC, so the log said
   `Tomcat started on port 8080`. Every call ended in `.block()`, so a Tomcat thread waited for each
   HTTP call. Now only WebFlux is on the classpath (the log says `Netty started`), controllers return
   `Mono`/`Flux`, and nothing blocks. A test checks the server is Netty.
2. **The configured `WebClient` bean was ignored.** The service received the bean and then replaced it
   with `WebClient.create(baseUrl)`. Now one bean is built from Spring's `WebClient.Builder`, with the
   base URL, a 1 s connect timeout and a response timeout (`user-service.timeout`, default 2 s).
3. **"Not found" looked like a user.** user-service answered a missing id with `200` and an empty
   `User`, so the client returned `{"id":null,"firstName":null,...}` with `200`. Now user-service
   returns `404` and the client passes the `404` on.
4. **No answer for a dead or slow user-service.** Now a refused connection or a timeout becomes a
   `502 Bad Gateway`, quickly.

## Calling many users at once

`GET /webclient-users/batch?ids=1,2,3` fetches each user from user-service, up to 8 calls in flight at
once (`flatMapSequential`), keeps the order of the ids, and skips ids that don't exist.

Measured locally with user-service set to answer each call in 300 ms (`SIMULATED_LATENCY=300ms`): one
user takes 0.32 s, and a batch of 11 ids takes about 0.67 s, two rounds of parallel calls, where one
after another would take 3.3 s. The client app had 37 threads in total while doing this.

## Run it locally

Needs Java 21 and Docker.

```bash
docker compose up -d
(cd user-service.demo && DB_PASSWORD=reactivelink-local-only ./mvnw spring-boot:run)
(cd webClient.demo && ./mvnw spring-boot:run)

curl -X POST localhost:8080/webclient-users -H 'Content-Type: application/json' \
     -d '{"firstName":"Asha","lastName":"Verma","age":24}'
curl localhost:8080/webclient-users/1
curl 'localhost:8080/webclient-users/batch?ids=1,2,3'
```

Set `SIMULATED_LATENCY=300ms` on user-service to see the parallel calls pay off.

## Tests

- `user-service.demo`: MySQL in Testcontainers; create and read, 404, 400.
- `webClient.demo`: WireMock in place of user-service; runs on Netty; 404 is passed on; a batch of six
  300 ms calls finishes in under 1 s, in order, without the missing id (with 1 call at a time it takes
  1.9 s and the test fails); a 3 s answer is cut off by the 1 s timeout with a 502; create returns 201.

## License

MIT, see [LICENSE](LICENSE).
