package com.parul.llmgateway.requestlog;

import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;

@Configuration
public class RequestLogConfig {

    @Bean(destroyMethod = "close")
    @ConditionalOnProperty(name = "gateway.request-log.enabled", havingValue = "true")
    public DynamoDbClient dynamoDbClient(@Value("${gateway.request-log.region}") String region) {
        return DynamoDbClient.builder()
                .region(Region.of(region))
                .overrideConfiguration(c -> c
                        .apiCallTimeout(Duration.ofSeconds(2))
                        .apiCallAttemptTimeout(Duration.ofSeconds(1)))
                .build();
    }
}