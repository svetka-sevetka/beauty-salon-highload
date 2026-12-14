package com.salon.bookingservice.grpc;

import com.salon.bookingservice.entity.Booking;
import com.salon.bookingservice.repository.BookingRepository;
import com.salon.bookingservice.repository.MasterRepository;
import io.grpc.Status;
import io.grpc.stub.StreamObserver;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;

@Service
@RequiredArgsConstructor
public class BookingGrpcServiceImpl extends BookingGrpcServiceGrpc.BookingGrpcServiceImplBase {

    private final BookingRepository bookingRepository;
    private final MasterRepository masterRepository;

    @Override
    @Transactional(readOnly = true)
    public void getBookingDetails(GetBookingRequest request, StreamObserver<BookingDetailsResponse> responseObserver) {
        Booking booking = bookingRepository.findById(request.getBookingId()).orElse(null);

        if (booking == null) {
            responseObserver.onError(Status.NOT_FOUND
                    .withDescription("Booking with ID " + request.getBookingId() + " not found")
                    .asRuntimeException());
            return;
        }

        BookingDetailsResponse response = BookingDetailsResponse.newBuilder()
                .setBookingId(booking.getId())
                .setClientName(booking.getClientName())
                .setClientPhone(booking.getClientPhone())
                .setMasterName(booking.getMaster().getName())
                .setServiceTitle(booking.getService().getTitle())
                .setPrice(booking.getService().getPrice().toPlainString())
                .setStartTime(booking.getStartTime().toString())
                .setEndTime(booking.getEndTime().toString())
                .setStatus(booking.getStatus())
                .build();

        responseObserver.onNext(response);
        responseObserver.onCompleted();
    }

    @Override
    @Transactional(readOnly = true)
    public void checkSlotAvailability(SlotAvailabilityRequest request, StreamObserver<SlotAvailabilityResponse> responseObserver) {
        if (!masterRepository.existsById(request.getMasterId())) {
            responseObserver.onError(Status.NOT_FOUND
                    .withDescription("Master with ID " + request.getMasterId() + " not found")
                    .asRuntimeException());
            return;
        }

        OffsetDateTime start = OffsetDateTime.parse(request.getStartTime());
        OffsetDateTime end = OffsetDateTime.parse(request.getEndTime());

        boolean busy = bookingRepository.existsOverlappingBooking(request.getMasterId(), start, end);

        SlotAvailabilityResponse response = SlotAvailabilityResponse.newBuilder()
                .setIsAvailable(!busy)
                .setMessage(busy ? "Slot is already booked" : "Slot is free")
                .build();

        responseObserver.onNext(response);
        responseObserver.onCompleted();
    }
}