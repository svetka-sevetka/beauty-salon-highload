package com.salon.notificationservice;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.jdbc.DataSourceBuilder;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

@Component
public class OutboxRelayWorker {

    private static final Logger log = LoggerFactory.getLogger(OutboxRelayWorker.class);

    private final JdbcTemplate outboxJdbcTemplate;
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;
    private final String topic;

    public OutboxRelayWorker(
            @Value("${outbox.datasource.url}") String url,
            @Value("${outbox.datasource.username}") String username,
            @Value("${outbox.datasource.password}") String password,
            @Value("${outbox.topic}") String topic,
            KafkaTemplate<String, String> kafkaTemplate,
            ObjectMapper objectMapper
    ) {
        DataSource outboxDataSource = DataSourceBuilder.create()
                .url(url)
                .username(username)
                .password(password)
                .build();
        this.outboxJdbcTemplate = new JdbcTemplate(outboxDataSource);
        this.kafkaTemplate = kafkaTemplate;
        this.objectMapper = objectMapper;
        this.topic = topic;
    }

    @Scheduled(fixedDelay = 3000)
    public void relayOutboxEvents() {
        var events = outboxJdbcTemplate.queryForList(
                "SELECT id, aggregate_id, event_type, payload::text AS payload " +
                        "FROM outbox_events WHERE status = 'NEW' ORDER BY created_at ASC LIMIT 50"
        );

        for (Map<String, Object> row : events) {
            UUID eventId = (UUID) row.get("id");
            String bookingId = String.valueOf(row.get("aggregate_id"));
            String eventType = String.valueOf(row.get("event_type"));
            String rawPayload = String.valueOf(row.get("payload"));

            try {
                Map<String, Object> envelope = new LinkedHashMap<>();
                envelope.put("eventId", eventId.toString());
                envelope.put("bookingId", Long.parseLong(bookingId));
                envelope.put("eventType", eventType);
                envelope.put("payload", rawPayload);

                String jsonMessage = objectMapper.writeValueAsString(envelope);

                // Ключ = bookingId -> все события по одной брони попадут в одну и ту же партицию Kafka
                var result = kafkaTemplate.send(topic, bookingId, jsonMessage).get(5, TimeUnit.SECONDS);

                outboxJdbcTemplate.update(
                        "UPDATE outbox_events SET status = 'PROCESSED' WHERE id = ?",
                        eventId
                );

                log.info("[OUTBOX RELAY] Отправлено событие {} (bookingId={}) в топик '{}' [partition={}, offset={}]",
                        eventType, bookingId, topic,
                        result.getRecordMetadata().partition(),
                        result.getRecordMetadata().offset());
            } catch (Exception e) {
                log.error("[OUTBOX RELAY] Ошибка при отправке события {}: {}", eventId, e.getMessage());
            }
        }
    }
}