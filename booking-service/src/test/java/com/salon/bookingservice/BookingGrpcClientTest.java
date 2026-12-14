package com.salon.bookingservice;

import com.salon.bookingservice.grpc.BookingDetailsResponse;
import com.salon.bookingservice.grpc.BookingGrpcServiceGrpc;
import com.salon.bookingservice.grpc.GetBookingRequest;
import com.salon.bookingservice.grpc.SlotAvailabilityRequest;
import com.salon.bookingservice.grpc.SlotAvailabilityResponse;
import io.grpc.ManagedChannel;
import io.grpc.ManagedChannelBuilder;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BookingGrpcClientTest {

    private ManagedChannel channel;
    private BookingGrpcServiceGrpc.BookingGrpcServiceBlockingStub stub;

    @BeforeEach
    void setUp() {
        channel = ManagedChannelBuilder.forAddress("localhost", 9090)
                .usePlaintext()
                .build();
        stub = BookingGrpcServiceGrpc.newBlockingStub(channel);
    }

    @AfterEach
    void tearDown() {
        if (channel != null) {
            channel.shutdownNow();
        }
    }

    @Test
    void shouldFetchBookingDetailsAndCheckSlotViaGrpc() {
        // 1. Запрос деталей существующей брони (id = 1, Milana)
        BookingDetailsResponse details = stub.getBookingDetails(
                GetBookingRequest.newBuilder().setBookingId(1L).build()
        );
        System.out.println("gRPC GetBookingDetails response:\n" + details);
        assertEquals("Milana", details.getClientName());
        assertEquals("CONFIRMED", details.getStatus());

        // 2. Проверка занятого слота (должен вернуть is_available = false)
        SlotAvailabilityResponse busySlot = stub.checkSlotAvailability(
                SlotAvailabilityRequest.newBuilder()
                        .setMasterId(1L)
                        .setStartTime("2026-12-20T09:00:00Z")
                        .setEndTime("2026-12-20T12:00:00Z")
                        .build()
        );
        System.out.println("gRPC Busy slot check: " + busySlot.getMessage());
        assertFalse(busySlot.getIsAvailable());

        // 3. Проверка свободного слота (должен вернуть is_available = true)
        SlotAvailabilityResponse freeSlot = stub.checkSlotAvailability(
                SlotAvailabilityRequest.newBuilder()
                        .setMasterId(1L)
                        .setStartTime("2026-12-25T10:00:00Z")
                        .setEndTime("2026-12-25T11:00:00Z")
                        .build()
        );
        System.out.println("gRPC Free slot check: " + freeSlot.getMessage());
        assertTrue(freeSlot.getIsAvailable());
    }
}