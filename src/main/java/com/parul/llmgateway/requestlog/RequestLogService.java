package com.parul.llmgateway.requestlog;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.annotation.PreDestroy;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.PutItemRequest;

@Service
public class RequestLogService {

    private static final Logger log = LoggerFactory.getLogger(RequestLogService.class);

    private final DynamoDbClient dynamo;
    private final String tableName;
    private final Duration ttl;
    private final Counter written;
    private final Counter failed;
    private final Counter dropped;
    private final ThreadPoolExecutor executor;

    public RequestLogService(ObjectProvider<DynamoDbClient> dynamoProvider,
                             MeterRegistry meterRegistry,
                             @Value("${gateway.request-log.table-name}") String tableName,
                             @Value("${gateway.request-log.ttl}") Duration ttl) {
        this.dynamo = dynamoProvider.getIfAvailable();
        this.tableName = tableName;
        this.ttl = ttl;
        this.written = Counter.builder("gateway.requestlog.writes").tag("result", "ok").register(meterRegistry);
        this.failed = Counter.builder("gateway.requestlog.writes").tag("result", "failed").register(meterRegistry);
        this.dropped = Counter.builder("gateway.requestlog.writes").tag("result", "dropped").register(meterRegistry);
        this.executor = new ThreadPoolExecutor(
                1, 1, 0L, TimeUnit.MILLISECONDS,
                new ArrayBlockingQueue<>(1000),
                runnable -> {
                    Thread thread = new Thread(runnable, "request-log");
                    thread.setDaemon(true);
                    return thread;
                },
                (runnable, pool) -> dropped.increment());
    }

    public void record(long tenantId, String source, long latencyMs) {
        if (dynamo == null) {
            return;
        }
        Instant now = Instant.now();
        Map<String, AttributeValue> item = Map.of(
                "day", text(now.atZone(ZoneOffset.UTC).toLocalDate().toString()),
                "sk", text(now + "#" + UUID.randomUUID()),
                "tenantId", number(tenantId),
                "source", text(source),
                "latencyMs", number(latencyMs),
                "expiresAt", number(now.plus(ttl).getEpochSecond()));
        executor.execute(() -> write(item));
    }

    private void write(Map<String, AttributeValue> item) {
        try {
            dynamo.putItem(PutItemRequest.builder().tableName(tableName).item(item).build());
            written.increment();
        } catch (RuntimeException e) {
            failed.increment();
            log.warn("Request log write failed: {}", e.getMessage());
        }
    }

    @PreDestroy
    void shutdown() throws InterruptedException {
        executor.shutdown();
        executor.awaitTermination(5, TimeUnit.SECONDS);
    }

    private static AttributeValue text(String value) {
        return AttributeValue.builder().s(value).build();
    }

    private static AttributeValue number(long value) {
        return AttributeValue.builder().n(Long.toString(value)).build();
    }
}