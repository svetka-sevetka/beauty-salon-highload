package com.salon.bookingservice.dto;

import lombok.Builder;
import lombok.Data;
import java.math.BigDecimal;
import java.time.OffsetDateTime;

@Data
@Builder
public class BookingEventPayload {
    private Long bookingId;
    private String clientName;
    private String clientPhone;
    private String masterName;
    private String serviceTitle;
    private BigDecimal price;
    private OffsetDateTime startTime;
    private OffsetDateTime endTime;
    private String status;
}