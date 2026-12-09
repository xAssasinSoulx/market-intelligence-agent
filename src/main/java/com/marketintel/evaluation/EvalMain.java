package com.marketintel.evaluation;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.marketintel.bootstrap.ApplicationContext;
import com.marketintel.bootstrap.BatchSession;
import com.marketintel.bootstrap.CliOptions;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.function.Function;

/** KUMA transport around the existing conversational agent, one isolated database per Case. */
public final class EvalMain {
    private static final ObjectMapper JSON = new ObjectMapper();
    private EvalMain() {}

    public static int run() {
        Path directory = null;
        try {
            directory = Files.createTempDirectory("marketintel-eval-");
            ApplicationContext app = ApplicationContext.create(
                    "jdbc:sqlite:" + directory.resolve("session.db"));
            BatchSession.signIn(app, CliOptions.parse(new String[]{"--guest"}));
            long userId = app.getSessionManager().getCurrentUser().getId();
            return process(new InputStreamReader(System.in, StandardCharsets.UTF_8),
                    new OutputStreamWriter(System.out, StandardCharsets.UTF_8),
                    input -> app.getFollowUp().handle(userId, input));
        } catch (Exception failure) {
            // Exception messages may include user input or provider details. Do not echo them.
            System.err.println("Evaluation execution failed (" + failure.getClass().getSimpleName() + ").");
            return 1;
        } finally {
            if (directory != null) {
                try (var files = Files.walk(directory)) {
                    for (Path path : files.sorted(java.util.Comparator.reverseOrder()).toList()) {
                        Files.deleteIfExists(path);
                    }
                } catch (IOException failure) {
                    System.err.println("Could not remove the temporary evaluation database.");
                }
            }
        }
    }

    static int process(Reader input, Writer output, Function<String, String> agent) throws IOException {
        BufferedReader reader = new BufferedReader(input);
        String line;
        while ((line = reader.readLine()) != null) {
            JsonNode request = JSON.readTree(line);
            if (request == null || !request.isObject()
                    || !request.path("id").isTextual() || !request.path("input").isTextual()
                    || !request.path("otlp").isObject()) {
                throw new IOException("Invalid evaluation envelope");
            }
            String answer;
            boolean exported = false;
            try (EvalTrace trace = EvalTrace.open(request.get("otlp"))) {
                answer = EvalTrace.invoke(() -> agent.apply(request.get("input").textValue()));
                if (trace != null) exported = trace.delivered();
            }
            if (answer == null) throw new IOException("Agent returned no answer");
            var response = JSON.createObjectNode();
            response.put("id", request.get("id").textValue());
            response.put("output", answer);
            response.put("telemetry_export_ok", exported);
            output.write(JSON.writeValueAsString(response));
            output.write('\n');
            output.flush();
        }
        return 0;
    }
}
