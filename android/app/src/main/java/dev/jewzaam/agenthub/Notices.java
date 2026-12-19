package dev.jewzaam.agenthub;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Pure logic, the Java twin of the board's host.js: what the owner has not seen, and what is new since last time. */
final class Notices {
    private Notices() {}

    static final class Row {
        final String id;
        final String name;
        final int n;
        final boolean asking;

        Row(String id, String name, int n, boolean asking) {
            this.id = id;
            this.name = name;
            this.n = n;
            this.asking = asking;
        }
    }

    static final class Notice {
        final String id;
        final String title;
        final String body;

        Notice(String id, String title, String body) {
            this.id = id;
            this.title = title;
            this.body = body;
        }
    }

    static final class Result {
        /** Snapshot to pass as `prev` next time. */
        final Map<String, Row> snap = new HashMap<>();
        /** Threads whose unread count rose or that started asking. Empty on the first report (baseline). */
        final List<Notice> notices = new ArrayList<>();
        /** Threads that were unread or asking and no longer are: their notification can go. */
        final List<String> cleared = new ArrayList<>();
        int total;
        int asking;
    }

    /** Main plus every session of a hub state payload (`sessions[]`, `unread{}`). */
    static List<Row> rows(String stateJson) throws JSONException {
        JSONObject s = new JSONObject(stateJson);
        JSONObject unread = s.optJSONObject("unread");
        List<Row> rows = new ArrayList<>();
        rows.add(new Row("main", "Main", unread == null ? 0 : unread.optInt("main", 0), false));
        JSONArray sessions = s.optJSONArray("sessions");
        for (int i = 0; sessions != null && i < sessions.length(); i++) {
            JSONObject t = sessions.getJSONObject(i);
            String id = t.getString("id");
            rows.add(new Row(id, t.optString("name", id), unread == null ? 0 : unread.optInt(id, 0), t.optBoolean("asking", false)));
        }
        return rows;
    }

    /** `prev` is null on the first call. */
    static Result diff(Map<String, Row> prev, List<Row> rows) {
        Result r = new Result();
        for (Row row : rows) {
            r.snap.put(row.id, row);
            r.total += row.n;
            if (row.asking) r.asking++;
            Row p = prev == null ? null : prev.get(row.id);
            int before = p == null ? 0 : p.n;
            if (prev != null) {
                if (row.asking && !(p != null && p.asking)) {
                    r.notices.add(new Notice(row.id, row.name, "Needs your answer"));
                } else if (row.n > before) {
                    int d = row.n - before;
                    r.notices.add(new Notice(row.id, row.name, d + " new message" + (d > 1 ? "s" : "")));
                }
                boolean was = p != null && (p.n > 0 || p.asking);
                if (was && row.n == 0 && !row.asking) r.cleared.add(row.id);
            }
        }
        return r;
    }
}
