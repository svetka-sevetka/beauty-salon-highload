package com.salon.bookingservice.service;

import com.salon.bookingservice.dto.BookingEventPayload;
import com.salon.bookingservice.dto.BookingResponse;
import com.salon.bookingservice.dto.CreateBookingRequest;
import com.salon.bookingservice.entity.Booking;
import com.salon.bookingservice.entity.IdempotencyRecord;
import com.salon.bookingservice.entity.Master;
import com.salon.bookingservice.entity.OutboxEvent;
import com.salon.bookingservice.entity.ServiceItem;
import com.salon.bookingservice.exception.ResourceNotFoundException;
import com.salon.bookingservice.exception.SlotConflictException;
import com.salon.bookingservice.repository.BookingRepository;
import com.salon.bookingservice.repository.IdempotencyRepository;
import com.salon.bookingservice.repository.MasterRepository;
import com.salon.bookingservice.repository.OutboxEventRepository;
import com.salon.bookingservice.repository.ServiceItemRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class BookingService {

    private final BookingRepository bookingRepository;
    private final MasterRepository masterRepository;
    private final ServiceItemRepository serviceItemRepository;
    private final OutboxEventRepository outboxEventRepository;
    private final IdempotencyRepository idempotencyRepository;
    private final ObjectMapper objectMapper;

    @Transactional
    public BookingResponse createBooking(CreateBookingRequest request, String idempotencyKey) {
        if (idempotencyKey != null && !idempotencyKey.isBlank()) {
            Optional<IdempotencyRecord> existingRecord = idempotencyRepository.findById(idempotencyKey);
            if (existingRecord.isPresent()) {
                return objectMapper.readValue(existingRecord.get().getResponseBody(), BookingResponse.class);
            }
        }

        Master master = masterRepository.findById(request.getMasterId())
                .orElseThrow(() -> new ResourceNotFoundException("Master with ID " + request.getMasterId() + " not found"));

        if (!Boolean.TRUE.equals(master.getIsActive())) {
            throw new IllegalStateException("Selected master is currently inactive");
        }

        ServiceItem service = serviceItemRepository.findById(request.getServiceId())
                .orElseThrow(() -> new ResourceNotFoundException("Service with ID " + request.getServiceId() + " not found"));

        OffsetDateTime startTime = request.getStartTime();
        OffsetDateTime endTime = startTime.plusMinutes(service.getDurationMinutes());

        if (bookingRepository.existsOverlappingBooking(master.getId(), startTime, endTime)) {
            throw new SlotConflictException("Master " + master.getName() + " is already booked for the selected time slot");
        }

        Booking booking = Booking.builder()
                .clientName(request.getClientName())
                .clientPhone(request.getClientPhone())
                .master(master)
                .service(service)
                .startTime(startTime)
                .endTime(endTime)
                .status("CONFIRMED")
                .build();

        Booking savedBooking = bookingRepository.saveAndFlush(booking);

        saveOutboxEvent(savedBooking, "BOOKING_CREATED");

        BookingResponse response = mapToResponse(savedBooking);

        if (idempotencyKey != null && !idempotencyKey.isBlank()) {
            IdempotencyRecord record = IdempotencyRecord.builder()
                    .idempotencyKey(idempotencyKey)
                    .responseBody(objectMapper.writeValueAsString(response))
                    .statusCode(HttpStatus.CREATED.value())
                    .createdAt(OffsetDateTime.now())
                    .build();
            idempotencyRepository.save(record);
        }

        return response;
    }

    @Transactional
    public BookingResponse cancelBooking(Long bookingId) {
        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("Booking with ID " + bookingId + " not found"));

        if ("CANCELLED".equals(booking.getStatus())) {
            throw new IllegalStateException("Booking is already cancelled");
        }

        booking.setStatus("CANCELLED");
        Booking updated = bookingRepository.saveAndFlush(booking);

        saveOutboxEvent(updated, "BOOKING_CANCELLED");

        return mapToResponse(updated);
    }

    @Transactional(readOnly = true)
    public List<BookingResponse> getAllBookings() {
        return bookingRepository.findAll().stream()
                .map(this::mapToResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<Master> getActiveMasters() {
        return masterRepository.findAllByIsActiveTrue();
    }

    @Transactional(readOnly = true)
    public List<ServiceItem> getAllServices() {
        return serviceItemRepository.findAll();
    }

    private void saveOutboxEvent(Booking booking, String eventType) {
        BookingEventPayload eventPayload = BookingEventPayload.builder()
                .bookingId(booking.getId())
                .clientName(booking.getClientName())
                .clientPhone(booking.getClientPhone())
                .masterName(booking.getMaster().getName())
                .serviceTitle(booking.getService().getTitle())
                .price(booking.getService().getPrice())
                .startTime(booking.getStartTime())
                .endTime(booking.getEndTime())
                .status(booking.getStatus())
                .build();

        String jsonPayload = objectMapper.writeValueAsString(eventPayload);

        OutboxEvent outboxEvent = OutboxEvent.builder()
                .aggregateType("BOOKING")
                .aggregateId(String.valueOf(booking.getId()))
                .eventType(eventType)
                .payload(jsonPayload)
                .status("NEW")
                .build();

        outboxEventRepository.save(outboxEvent);
    }

    private BookingResponse mapToResponse(Booking booking) {
        return BookingResponse.builder()
                .id(booking.getId())
                .clientName(booking.getClientName())
                .clientPhone(booking.getClientPhone())
                .masterId(booking.getMaster().getId())
                .masterName(booking.getMaster().getName())
                .serviceId(booking.getService().getId())
                .serviceTitle(booking.getService().getTitle())
                .price(booking.getService().getPrice())
                .startTime(booking.getStartTime())
                .endTime(booking.getEndTime())
                .status(booking.getStatus())
                .build();
    }
}