package dev.jewzaam.agenthub;

import static org.junit.Assert.assertEquals;

import java.util.ArrayList;
import java.util.List;
import org.junit.Test;

public class SseTest {
    private static List<String> run(String... lines) {
        List<String> out = new ArrayList<>();
        Sse s = new Sse((n, d) -> out.add(n + "=" + d));
        for (String l : lines) s.feed(l);
        return out;
    }

    @Test
    public void parsesNamedEvents() {
        assertEquals(List.of("state={\"a\":1}"), run("event: state", "data: {\"a\":1}", ""));
    }

    @Test
    public void ignoresPingComments() {
        assertEquals(List.of(), run(": ping", ""));
    }

    @Test
    public void joinsMultipleDataLinesAndDefaultsTheName() {
        assertEquals(List.of("message=a\nb"), run("data: a", "data: b", ""));
    }

    @Test
    public void emitsNothingUntilTheBlankLine() {
        assertEquals(List.of(), run("event: state", "data: x"));
    }

    @Test
    public void theNameDoesNotLeakIntoTheNextEvent() {
        assertEquals(List.of("state=1", "message=2"), run("event: state", "data: 1", "", "data: 2", ""));
    }
}
