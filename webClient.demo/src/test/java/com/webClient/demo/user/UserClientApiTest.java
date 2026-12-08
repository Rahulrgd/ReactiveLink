package com.webClient.demo.user;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.web.reactive.context.ReactiveWebServerApplicationContext;
import org.springframework.boot.web.embedded.netty.NettyWebServer;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;

import com.github.tomakehurst.wiremock.client.WireMock;
import com.github.tomakehurst.wiremock.junit5.WireMockExtension;

/** The WebClient app against a fake user-service (WireMock). */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "user-service.timeout=1s")
class UserClientApiTest {

    @RegisterExtension
    static WireMockExtension userService = WireMockExtension.newInstance()
            .options(wireMockConfig().dynamicPort())
            .build();

    @DynamicPropertySource
    static void userServiceUrl(DynamicPropertyRegistry registry) {
        registry.add("user-service.base-url", userService::baseUrl);
    }

    @Autowired
    WebTestClient client;

    @Autowired
    ReactiveWebServerApplicationContext context;

    @Test
    void runsOnNettyNotTomcat() {
        assertThat(context.getWebServer()).isInstanceOf(NettyWebServer.class);
    }

    @Test
    void readsOneUser() {
        userService.stubFor(WireMock.get("/users/1").willReturn(okJson(user(1))));

        client.get().uri("/webclient-users/1").exchange()
                .expectStatus().isOk()
                .expectBody().jsonPath("$.firstName").isEqualTo("User1");
    }

    @Test
    void missingUserStays404() {
        userService.stubFor(WireMock.get("/users/7").willReturn(aResponse().withStatus(404)));

        client.get().uri("/webclient-users/7").exchange().expectStatus().isNotFound();
    }

    @Test
    void batchCallsRunInParallelKeepOrderAndSkipMissing() {
        for (int id = 1; id <= 5; id++) {
            userService.stubFor(WireMock.get("/users/" + id).willReturn(okJson(user(id)).withFixedDelay(300)));
        }
        userService.stubFor(WireMock.get("/users/99").willReturn(aResponse().withStatus(404).withFixedDelay(300)));

        // Warm-up: the first call in a fresh JVM pays for class loading and opening connections.
        client.get().uri("/webclient-users/batch?ids=1,2").exchange().expectStatus().isOk();
        userService.resetRequests();

        long start = System.nanoTime();
        client.get().uri("/webclient-users/batch?ids=5,1,99,3,2,4").exchange()
                .expectStatus().isOk()
                .expectBodyList(User.class)
                .value(users -> assertThat(users).extracting(User::id).containsExactly(5, 1, 3, 2, 4));
        long millis = (System.nanoTime() - start) / 1_000_000;

        // Six calls of 300 ms each: one after another would take 1.8 s or more.
        assertThat(millis).isLessThan(1_000);
        userService.verify(6, WireMock.getRequestedFor(WireMock.urlPathMatching("/users/\\d+")));
    }

    @Test
    void slowUserServiceGives502AfterTheTimeout() {
        userService.stubFor(WireMock.get("/users/1").willReturn(okJson(user(1)).withFixedDelay(3_000)));

        long start = System.nanoTime();
        client.get().uri("/webclient-users/1").exchange().expectStatus().isEqualTo(502);
        long millis = (System.nanoTime() - start) / 1_000_000;

        assertThat(millis).isBetween(900L, 2_000L);
    }

    @Test
    void createsUser() {
        userService.stubFor(WireMock.post(urlPathEqualTo("/users")).willReturn(aResponse()
                .withStatus(201).withHeader("Content-Type", "application/json").withBody(user(10))));

        client.post().uri("/webclient-users")
                .bodyValue(new NewUser("User10", "Test", 30))
                .exchange()
                .expectStatus().isCreated()
                .expectBody().jsonPath("$.id").isEqualTo(10);
    }

    private static String user(int id) {
        return "{\"id\":%d,\"firstName\":\"User%d\",\"lastName\":\"Test\",\"age\":30}".formatted(id, id);
    }
}
