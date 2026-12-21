package com.ems.payroll.config;

import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

@Configuration
public class RestClientConfig {

    @Bean
    @LoadBalanced
    public RestClient.Builder restClientBuilder() {

        SimpleClientHttpRequestFactory factory =
                new SimpleClientHttpRequestFactory();

        // Maximum connection waiting time: 2 seconds
        factory.setConnectTimeout(2000);

        // Maximum socket read waiting time: 3 seconds
        factory.setReadTimeout(3000);

        return RestClient.builder()
                .requestFactory(factory);
    }
}