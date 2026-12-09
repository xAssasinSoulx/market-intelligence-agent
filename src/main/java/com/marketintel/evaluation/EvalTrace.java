package com.marketintel.evaluation;

import com.fasterxml.jackson.databind.*;
import com.marketintel.model.*;
import io.opentelemetry.api.trace.*;
import io.opentelemetry.context.Scope;
import io.opentelemetry.exporter.otlp.http.trace.OtlpHttpSpanExporter;
import io.opentelemetry.sdk.trace.SdkTracerProvider;
import io.opentelemetry.sdk.trace.export.SimpleSpanProcessor;
import io.opentelemetry.sdk.trace.export.SpanExporter;
import io.opentelemetry.sdk.trace.data.SpanData;
import io.opentelemetry.sdk.common.CompletableResultCode;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

/** Targeted observation of this project's custom HTTP/model and tool boundaries.
 * No global exporter: each Input owns its current receiver credentials.
 */
public final class EvalTrace implements AutoCloseable {
    private static final ThreadLocal<EvalTrace> CURRENT = new ThreadLocal<>();
    private static final ObjectMapper JSON = new ObjectMapper().findAndRegisterModules();
    private final SdkTracerProvider provider;
    private final List<CompletableResultCode> exports = new ArrayList<>();

    private EvalTrace(JsonNode settings) {
        String endpoint = settings.path("OTEL_EXPORTER_OTLP_TRACES_ENDPOINT").asText();
        String headers = settings.path("OTEL_EXPORTER_OTLP_TRACES_HEADERS").asText();
        if (!settings.path("OTEL_EXPORTER_OTLP_TRACES_PROTOCOL").asText().equals("http/protobuf")
                || !headers.startsWith("Authorization=Bearer ")) {
            throw new IllegalArgumentException("Unsupported trace settings");
        }
        SpanExporter delegate = OtlpHttpSpanExporter.builder().setEndpoint(endpoint)
                .addHeader("Authorization", headers.substring("Authorization=".length()))
                .setTimeout(Duration.ofSeconds(3)).build();
        SpanExporter checked = new SpanExporter() {
            public CompletableResultCode export(Collection<SpanData> spans) {
                var result = delegate.export(spans); exports.add(result); return result;
            }
            public CompletableResultCode flush() { return delegate.flush(); }
            public CompletableResultCode shutdown() { return delegate.shutdown(); }
        };
        provider = SdkTracerProvider.builder().addSpanProcessor(SimpleSpanProcessor.create(checked)).build();
        CURRENT.set(this);
    }

    static EvalTrace open(JsonNode settings) {
        try { return new EvalTrace(settings); }
        catch (RuntimeException failure) {
            System.err.println("Trace configuration unavailable; returning the actual agent answer.");
            return null;
        }
    }

    static String invoke(Supplier<String> action) {
        return observe("invoke_agent market-intelligence", "invoke_agent", Map.of(), action, false);
    }

    public static String model(String model, String body, Supplier<String> action) {
        // This is a custom JDK HttpClient, not an instrumented OpenAI Java SDK.
        // Capture actual prompt content at its real call boundary; never capture HTTP headers.
        String content = body;
        try { content = JSON.readTree(body).path("contents").toString(); }
        catch (Exception ignored) { content = "[unparsed request body]"; }
        return observe("chat " + model, "chat", Map.of(
                "gen_ai.request.model", model, "gen_ai.provider.name", "google",
                "gen_ai.input.messages", content), action, true);
    }

    public static ToolResult tool(ToolRequest request, Supplier<ToolResult> action) {
        return observe("execute_tool " + request.getAction(), "execute_tool", Map.of(
                "gen_ai.tool.name", request.getAction().name(),
                "gen_ai.tool.call.arguments", json(request.getArguments())), action, false);
    }

    private static <T> T observe(String name, String operation, Map<String,String> attributes,
                                  Supplier<T> action, boolean model) {
        EvalTrace current = CURRENT.get();
        if (current == null) return action.get();
        Span span = current.provider.get("marketintel.kuma.custom-boundaries").spanBuilder(name).startSpan();
        span.setAttribute("gen_ai.operation.name", operation);
        attributes.forEach(span::setAttribute);
        try (Scope scope = span.makeCurrent()) {
            T result = action.get();
            if (model) span.setAttribute("gen_ai.output.messages",
                    json(List.of(Map.of("role", "assistant", "content", result))));
            else if (operation.equals("execute_tool")) span.setAttribute("gen_ai.tool.call.result", json(result));
            span.setStatus(StatusCode.OK);
            return result;
        } catch (RuntimeException failure) {
            span.setStatus(StatusCode.ERROR);
            span.setAttribute("error.type", failure.getClass().getSimpleName());
            throw failure;
        } finally { span.end(); }
    }

    private static String json(Object value) {
        try { return JSON.writeValueAsString(value); }
        catch (Exception failure) { return "{\"capture_error\":\"serialization unavailable\"}"; }
    }

    boolean delivered() {
        return provider.forceFlush().join(4, TimeUnit.SECONDS).isSuccess() && !exports.isEmpty()
                && CompletableResultCode.ofAll(exports).join(4, TimeUnit.SECONDS).isSuccess();
    }

    public void close() {
        CURRENT.remove();
        provider.close();
    }
}
