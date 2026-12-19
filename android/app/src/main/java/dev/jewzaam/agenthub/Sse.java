package dev.jewzaam.agenthub;

/** Line parser for a text/event-stream: feed lines without their terminator, get one callback per event. */
final class Sse {
    interface Listener {
        void onEvent(String name, String data);
    }

    private final Listener listener;
    private String name = "message";
    private final StringBuilder data = new StringBuilder();
    private boolean has;

    Sse(Listener listener) {
        this.listener = listener;
    }

    void feed(String line) {
        if (line.isEmpty()) {
            if (has) listener.onEvent(name, data.toString());
            name = "message";
            data.setLength(0);
            has = false;
        } else if (line.startsWith(":")) {
            // comment (the hub's ping)
        } else if (line.startsWith("event:")) {
            name = line.substring(6).trim();
        } else if (line.startsWith("data:")) {
            String v = line.substring(5);
            if (v.startsWith(" ")) v = v.substring(1);
            if (has) data.append('\n');
            data.append(v);
            has = true;
        }
    }
}
