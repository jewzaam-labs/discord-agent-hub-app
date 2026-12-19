package dev.jewzaam.agenthub;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;

public class NoticesTest {
    private static Notices.Row row(String id, int n, boolean asking) {
        return new Notices.Row(id, "T-" + id, n, asking);
    }

    @Test
    public void firstReportIsABaselineWithoutNotices() {
        Notices.Result r = Notices.diff(null, Arrays.asList(row("main", 0, false), row("a", 3, true)));
        assertTrue(r.notices.isEmpty());
        assertEquals(3, r.total);
        assertEquals(1, r.asking);
    }

    @Test
    public void noticesOnlyForIncreasesAndNewQuestions() {
        Notices.Result first = Notices.diff(null, Arrays.asList(row("main", 0, false), row("a", 1, false), row("b", 0, false)));
        Notices.Result r = Notices.diff(first.snap, Arrays.asList(row("main", 0, false), row("a", 3, false), row("b", 0, true), row("c", 1, false)));
        assertEquals(3, r.notices.size());
        assertEquals("2 new messages", r.notices.get(0).body);
        assertEquals("Needs your answer", r.notices.get(1).body);
        assertEquals("1 new message", r.notices.get(2).body);
        assertEquals(4, r.total);
    }

    @Test
    public void readingAThreadClearsItsNotificationAndRaisesNothing() {
        Notices.Result first = Notices.diff(null, Arrays.asList(row("a", 2, true)));
        Notices.Result r = Notices.diff(first.snap, Arrays.asList(row("a", 0, false)));
        assertTrue(r.notices.isEmpty());
        assertEquals(Arrays.asList("a"), r.cleared);
    }

    @Test
    public void anUnchangedQuestionRaisesNothing() {
        Notices.Result first = Notices.diff(null, Arrays.asList(row("a", 2, true)));
        assertTrue(Notices.diff(first.snap, Arrays.asList(row("a", 2, true))).notices.isEmpty());
    }

    @Test
    public void rowsReadsMainSessionsAndUnreadCounts() throws Exception {
        List<Notices.Row> rows = Notices.rows("{\"sessions\":[{\"id\":\"a\",\"name\":\"A\",\"asking\":true},{\"id\":\"b\"}],\"unread\":{\"main\":1,\"a\":2}}");
        assertEquals(3, rows.size());
        assertEquals(1, rows.get(0).n);
        assertEquals(2, rows.get(1).n);
        assertTrue(rows.get(1).asking);
        assertEquals("b", rows.get(2).name);
        assertEquals(0, rows.get(2).n);
    }

    @Test
    public void rowsToleratesAStateWithoutUnread() throws Exception {
        assertEquals(1, Notices.rows("{}").size());
    }

    @Test(expected = org.json.JSONException.class)
    public void rowsRejectsMalformedJson() throws Exception {
        Notices.rows("not json");
    }

    @Test
    public void totalIsZeroForAnEmptyList() {
        assertEquals(0, Notices.diff(new java.util.HashMap<String, Notices.Row>(), new ArrayList<Notices.Row>()).total);
    }
}
