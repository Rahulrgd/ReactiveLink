package com.webClient.demo.config;

import java.net.URI;
import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("user-service")
public record UserServiceProperties(URI baseUrl, Duration timeout) {
}
