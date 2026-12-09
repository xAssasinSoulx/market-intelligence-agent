package com.marketintel.evaluation;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import java.io.*;
import java.util.concurrent.atomic.AtomicReference;
import static org.junit.jupiter.api.Assertions.*;

class EvalMainTest {
    private static String request(String id, String input) throws Exception {
        return new ObjectMapper().writeValueAsString(java.util.Map.of(
                "id", id, "input", input, "otlp", java.util.Map.of())) + "\n";
    }

    @Test void preservesStateAndIdsAcrossTurnsAndEscapesOutput() throws Exception {
        AtomicReference<String> memory = new AtomicReference<>();
        StringWriter output = new StringWriter();
        int code = EvalMain.process(new StringReader(request("a", "NVDA") + request("b", "it")),
                output, text -> {
                    if (!text.equals("it")) memory.set(text);
                    return "Symbol: \"" + memory.get() + "\"\nsecond line";
                });
        String[] lines = output.toString().split("\n");
        assertEquals(0, code);
        assertEquals(2, lines.length);
        var first = new ObjectMapper().readTree(lines[0]);
        var second = new ObjectMapper().readTree(lines[1]);
        assertEquals("a", first.get("id").asText());
        assertEquals("b", second.get("id").asText());
        assertEquals(first.get("output"), second.get("output"));
        assertTrue(second.get("output").asText().contains("\"NVDA\"\n"));
        assertFalse(second.get("telemetry_export_ok").asBoolean());
    }

    @Test void flushesEachResponseBeforeReadingNextInput() throws Exception {
        StringWriter destination = new StringWriter();
        int[] flushes = {0};
        Writer output = new FilterWriter(destination) {
            @Override public void flush() { flushes[0]++; }
        };
        EvalMain.process(new StringReader(request("1", "a") + request("2", "b")), output, text -> text);
        assertEquals(2, flushes[0]);
    }

    @Test void rejectsMalformedEnvelopeWithoutCallingAgent() {
        for (String input : new String[]{"oops\n", "{}\n", "{\"id\":1,\"input\":\"x\",\"otlp\":{}}\n"}) {
            assertThrows(IOException.class, () -> EvalMain.process(new StringReader(input),
                    new StringWriter(), text -> { fail("Must not invoke agent"); return ""; }));
        }
    }

    @Test void doesNotTurnAgentFailureIntoSuccessfulAnswer() throws Exception {
        StringWriter output = new StringWriter();
        assertThrows(IllegalStateException.class, () -> EvalMain.process(new StringReader(request("1", "x")),
                output, text -> { throw new IllegalStateException("failure"); }));
        assertEquals("", output.toString());
    }

    @Test void handlesEofAndRejectsNullAnswers() throws Exception {
        assertEquals(0, EvalMain.process(new StringReader(""), new StringWriter(), text -> text));
        assertThrows(IOException.class, () -> EvalMain.process(new StringReader(request("1", "x")),
                new StringWriter(), text -> null));
    }
}
