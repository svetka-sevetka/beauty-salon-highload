package com.salon.bookingservice.controller;

import com.salon.bookingservice.dto.BookingResponse;
import com.salon.bookingservice.dto.CreateBookingRequest;
import com.salon.bookingservice.entity.Master;
import com.salon.bookingservice.entity.ServiceItem;
import com.salon.bookingservice.service.BookingService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class BookingController {

    private final BookingService bookingService;

    @GetMapping("/masters")
    public List<Master> getMasters() {
        return bookingService.getActiveMasters();
    }

    @GetMapping("/services")
    public List<ServiceItem> getServices() {
        return bookingService.getAllServices();
    }

    @GetMapping("/bookings")
    public List<BookingResponse> getBookings() {
        return bookingService.getAllBookings();
    }

    @PostMapping("/bookings")
    public ResponseEntity<BookingResponse> createBooking(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody CreateBookingRequest request) {
        BookingResponse response = bookingService.createBooking(request, idempotencyKey);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @PatchMapping("/bookings/{id}/cancel")
    public BookingResponse cancelBooking(@PathVariable Long id) {
        return bookingService.cancelBooking(id);
    }
}