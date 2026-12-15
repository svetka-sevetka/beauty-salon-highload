package com.salon.notificationservice;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.salon.bookingservice.grpc.BookingDetailsResponse;
import com.salon.bookingservice.grpc.BookingGrpcServiceGrpc;
import com.salon.bookingservice.grpc.GetBookingRequest;
import io.grpc.ManagedChannel;
import io.grpc.ManagedChannelBuilder;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Service;

import java.time.OffsetDateTime;

@Service
public class BookingEventConsumer {

    private static final Logger log = LoggerFactory.getLogger(BookingEventConsumer.class);

    private final NotificationRepository notificationRepository;
    private final ObjectMapper objectMapper;
    private final ManagedChannel grpcChannel;
    private final BookingGrpcServiceGrpc.BookingGrpcServiceBlockingStub bookingGrpcStub;

    public BookingEventConsumer(
            NotificationRepository notificationRepository,
            ObjectMapper objectMapper,
            @Value("${grpc.booking-service.host}") String grpcHost,
            @Value("${grpc.booking-service.port}") int grpcPort
    ) {
        this.notificationRepository = notificationRepository;
        this.objectMapper = objectMapper;
        this.grpcChannel = ManagedChannelBuilder.forAddress(grpcHost, grpcPort)
                .usePlaintext()
                .build();
        this.bookingGrpcStub = BookingGrpcServiceGrpc.newBlockingStub(grpcChannel);
    }

    @KafkaListener(topics = "${outbox.topic}", groupId = "${spring.kafka.consumer.group-id}")
    public void handleBookingEvent(
            String rawMessage,
            @Header(KafkaHeaders.RECEIVED_PARTITION) int partition
    ) {
        try {
            JsonNode node = objectMapper.readTree(rawMessage);
            String eventId = node.get("eventId").asText();
            long bookingId = node.get("bookingId").asLong();
            String eventType = node.get("eventType").asText();

            // Идемпотентность консьюмера: не дублируем уведомление при повторной доставке
            if (notificationRepository.existsByEventId(eventId)) {
                log.info("[KAFKA CONSUMER] Событие {} уже обработано, пропускаем.", eventId);
                return;
            }

            // Синхронный gRPC-вызов в booking-service на порт 9090
            BookingDetailsResponse details = bookingGrpcStub.getBookingDetails(
                    GetBookingRequest.newBuilder()
                            .setBookingId(bookingId)
                            .build()
            );

            String text = "BOOKING_CANCELLED".equals(eventType)
                    ? String.format("Отмена записи #%d: клиент %s (%s), услуга «%s», мастер %s, время %s",
                    bookingId, details.getClientName(), details.getClientPhone(),
                    details.getServiceTitle(), details.getMasterName(), details.getStartTime())
                    : String.format("Подтверждена запись #%d: клиент %s (%s), услуга «%s» (%s ₽), мастер %s, время %s",
                    bookingId, details.getClientName(), details.getClientPhone(),
                    details.getServiceTitle(), details.getPrice(),
                    details.getMasterName(), details.getStartTime());

            NotificationEntity entity = new NotificationEntity();
            entity.setEventId(eventId);
            entity.setBookingId(bookingId);
            entity.setEventType(eventType);
            entity.setClientName(details.getClientName());
            entity.setClientPhone(details.getClientPhone());
            entity.setServiceTitle(details.getServiceTitle());
            entity.setMasterName(details.getMasterName());
            entity.setKafkaPartition(partition);
            entity.setMessage(text);
            entity.setCreatedAt(OffsetDateTime.now());

            notificationRepository.save(entity);

            log.info("[NOTIFICATION SAVED] [partition={}] {}", partition, text);
        } catch (Exception e) {
            log.error("[KAFKA CONSUMER] Ошибка обработки сообщения '{}': {}", rawMessage, e.getMessage(), e);
        }
    }

    @PreDestroy
    public void shutdown() {
        grpcChannel.shutdown();
    }
}