package com.salon.bookingservice.config;

import com.salon.bookingservice.grpc.BookingGrpcServiceImpl;
import io.grpc.Server;
import io.grpc.ServerBuilder;
import io.grpc.protobuf.services.ProtoReflectionService;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Configuration;

import java.io.IOException;

@Slf4j
@Configuration
@RequiredArgsConstructor
public class GrpcServerConfig {

    private final BookingGrpcServiceImpl bookingGrpcService;
    private Server server;

    @PostConstruct
    public void startGrpcServer() throws IOException {
        server = ServerBuilder.forPort(9090)
                .addService(bookingGrpcService)
                .addService(ProtoReflectionService.newInstance())
                .build()
                .start();
        log.info("gRPC Server started successfully on port 9090");
    }

    @PreDestroy
    public void stopGrpcServer() {
        if (server != null) {
            server.shutdown();
            log.info("gRPC Server stopped");
        }
    }
}