package com.marketintel.evaluation;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import java.net.InetSocketAddress;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.jupiter.api.Assertions.*;

class EvalTraceTest {
    @Test void confirmsDeliveryOnlyAfterReceiverAcceptsExport() throws Exception {
        AtomicInteger received = new AtomicInteger();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/traces", exchange -> {
            assertEquals("Bearer local-test", exchange.getRequestHeaders().getFirst("Authorization"));
            received.addAndGet(exchange.getRequestBody().readAllBytes().length);
            exchange.sendResponseHeaders(200, -1);
            exchange.close();
        });
        server.start();
        try (EvalTrace trace = EvalTrace.open(settings(server.getAddress().getPort()))) {
            assertNotNull(trace);
            assertFalse(trace.delivered(), "An empty trace is not a successful export");
            assertEquals("actual result", EvalTrace.invoke(() -> "actual result"));
            assertTrue(trace.delivered());
            assertTrue(received.get() > 0);
        } finally { server.stop(0); }
        assertEquals("after close", EvalTrace.invoke(() -> "after close"));
    }

    @Test void rejectedExportDoesNotDiscardTheRealAnswer() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/traces", exchange -> {
            exchange.getRequestBody().readAllBytes();
            exchange.sendResponseHeaders(401, -1);
            exchange.close();
        });
        server.start();
        try (EvalTrace trace = EvalTrace.open(settings(server.getAddress().getPort()))) {
            assertEquals("actual result", EvalTrace.invoke(() -> "actual result"));
            assertFalse(trace.delivered());
        } finally { server.stop(0); }
    }

    private static com.fasterxml.jackson.databind.JsonNode settings(int port) {
        return new ObjectMapper().createObjectNode()
                .put("OTEL_EXPORTER_OTLP_TRACES_ENDPOINT", "http://127.0.0.1:" + port + "/v1/traces")
                .put("OTEL_EXPORTER_OTLP_TRACES_PROTOCOL", "http/protobuf")
                .put("OTEL_EXPORTER_OTLP_TRACES_HEADERS", "Authorization=Bearer local-test");
    }
}
