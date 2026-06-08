package com.cgi.reservation.client.config;

import java.net.http.HttpClient;
import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/**
 * RestClient for the credit-card-payment-service.
 */
@Configuration
public class RestClientConfig {

    @Bean
    public RestClient creditCardPaymentRestClient(
            @Value("${credit-card-payment-service.base-url}") String baseUrl,
            @Value("${credit-card-payment-service.connect-timeout-ms:5000}") int connectTimeoutMs,
            @Value("${credit-card-payment-service.read-timeout-ms:5000}") int readTimeoutMs) {


        // Pin to HTTP/1.1: upstream (WireMock) is HTTP/1.1-only, so skip the JDK client's
        // default h2c upgrade attempt and the first-request latency it adds.
        HttpClient httpClient = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(Duration.ofMillis(connectTimeoutMs))
                .build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(httpClient);
        factory.setReadTimeout(Duration.ofMillis(readTimeoutMs));

        return RestClient.builder()
                .baseUrl(baseUrl)
                .requestFactory(factory)
                .build();
    }
}
