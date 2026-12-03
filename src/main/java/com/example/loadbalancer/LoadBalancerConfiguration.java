package com.example.loadbalancer;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

/**
 * ⚙️ Registers the round-robin interceptor and a {@link RestClient} pre-wired with it:
 * Any consumer injecting this RestClient can call logical service URLs such as
 * http://inventory-service/items without Spring Cloud or an external service registry.
 */
@Configuration
@EnableConfigurationProperties(LoadBalancerProperties.class)
public class LoadBalancerConfiguration {

    @Bean
    public RoundRobinLoadBalancerInterceptor roundRobinLoadBalancerInterceptor(
            LoadBalancerProperties properties) {
        return new RoundRobinLoadBalancerInterceptor(properties);
    }

    /**
     * ✅ Builds the RestClient bean using Spring Boot's auto-configured RestClient.Builder
     * (when available) so converters and customizers are preserved alongside our interceptor.
     */
    @Bean
    public RestClient loadBalancedRestClient(
            ObjectProvider<RestClient.Builder> builderProvider,
            RoundRobinLoadBalancerInterceptor loadBalancerInterceptor) {
        RestClient.Builder builder = builderProvider.getIfAvailable(RestClient::builder);
        return builder.requestInterceptor(loadBalancerInterceptor).build();
    }
}
