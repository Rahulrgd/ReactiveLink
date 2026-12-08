package com.webClient.demo.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.reactive.ReactorClientHttpConnector;
import org.springframework.web.reactive.function.client.WebClient;

import io.netty.channel.ChannelOption;
import reactor.netty.http.client.HttpClient;

@Configuration
public class WebClientConfig {

    /**
     * Built from Spring's WebClient.Builder (so it gets the app's codecs and metrics),
     * with the base URL and timeouts in one place.
     */
    @Bean
    WebClient userServiceClient(WebClient.Builder builder, UserServiceProperties props) {
        HttpClient http = HttpClient.create()
                .option(ChannelOption.CONNECT_TIMEOUT_MILLIS, 1_000)
                .responseTimeout(props.timeout());
        return builder
                .baseUrl(props.baseUrl().toString())
                .clientConnector(new ReactorClientHttpConnector(http))
                .build();
    }
}
