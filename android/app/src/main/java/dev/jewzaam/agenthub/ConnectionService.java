package dev.jewzaam.agenthub;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.util.Log;
import android.webkit.CookieManager;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Foreground service: holds the hub's /api/events stream open with the board's sign-in cookie and raises a notification
 * for every thread that gets new messages or a question. Quiet while the board is on screen (the board marks it read).
 */
public final class ConnectionService extends Service {
    private static final String TAG = "AgentHub";
    private static final String CH_STATUS = "status";
    private static final String CH_ALERTS = "alerts";
    private static final int STATUS_ID = 1;

    private volatile Thread worker;
    private volatile boolean stopped;
    private Map<String, Notices.Row> snap;
    private int lastTotal = -1;

    @Override
    public void onCreate() {
        super.onCreate();
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel(CH_STATUS, "Connection", NotificationManager.IMPORTANCE_MIN));
        NotificationChannel alerts = new NotificationChannel(CH_ALERTS, "Threads", NotificationManager.IMPORTANCE_HIGH);
        alerts.setLockscreenVisibility(Notification.VISIBILITY_PRIVATE);
        nm.createNotificationChannel(alerts);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        startForeground(STATUS_ID, status("Connecting"));
        if (worker == null) {
            stopped = false;
            worker = new Thread(this::run, "agenthub-events");
            worker.start();
        }
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        stopped = true;
        Thread t = worker;
        if (t != null) t.interrupt();
        worker = null;
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private Notification status(String text) {
        PendingIntent open = PendingIntent.getActivity(this, 0, new Intent(this, BoardActivity.class), PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this, CH_STATUS)
                .setSmallIcon(R.drawable.ic_notify)
                .setContentTitle("Agent Hub")
                .setContentText(text)
                .setContentIntent(open)
                .setOngoing(true)
                .build();
    }

    private void setStatus(String text) {
        getSystemService(NotificationManager.class).notify(STATUS_ID, status(text));
    }

    private void run() {
        long backoff = 5_000;
        while (!stopped) {
            try {
                String url = Config.url(this);
                String origin = url == null ? null : Config.origin(url);
                if (origin == null) {
                    setStatus("Set the board URL in the app");
                    sleep(30_000);
                    continue;
                }
                String cookie = cookieFor(origin);
                if (cookie == null || cookie.isEmpty()) {
                    setStatus("Sign in in the app");
                    sleep(30_000);
                    continue;
                }
                stream(origin, cookie);
                backoff = 5_000;
            } catch (InterruptedException e) {
                return;
            } catch (SignInException e) {
                setStatus("Sign in again in the app");
                try {
                    sleep(30_000);
                } catch (InterruptedException ie) {
                    return;
                }
            } catch (Exception e) {
                Log.w(TAG, "event stream: " + e);
                setStatus("Reconnecting");
                try {
                    sleep(backoff);
                } catch (InterruptedException ie) {
                    return;
                }
                backoff = Math.min(backoff * 2, 60_000);
            }
        }
    }

    private void sleep(long ms) throws InterruptedException {
        Thread.sleep(ms);
    }

    /** CookieManager is main-thread friendly: ask it there and wait. */
    private String cookieFor(String origin) throws InterruptedException, java.io.IOException {
        AtomicReference<String> out = new AtomicReference<>();
        CountDownLatch done = new CountDownLatch(1);
        new Handler(Looper.getMainLooper()).post(() -> {
            out.set(CookieManager.getInstance().getCookie(origin));
            done.countDown();
        });
        // a timeout is not a missing sign-in: log it and let run() reconnect with backoff
        if (!done.await(5, TimeUnit.SECONDS)) throw new java.io.IOException("cookie lookup timed out");
        return out.get();
    }

    private static final class SignInException extends Exception {}

    private void stream(String origin, String cookie) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(origin + "/api/events").openConnection();
        try {
            // the sign-in cookie must only ever go to the board origin: never follow a redirect with it
            c.setInstanceFollowRedirects(false);
            c.setRequestProperty("Cookie", cookie);
            c.setRequestProperty("Accept", "text/event-stream");
            c.setConnectTimeout(15_000);
            c.setReadTimeout(180_000); // the hub pings; silence for 3 minutes means a dead connection
            int code = c.getResponseCode();
            if (code == 401 || code == 403) throw new SignInException();
            if (code != 200) throw new java.io.IOException("HTTP " + code);
            snap = null; // a fresh stream starts with a state event: that is the baseline again
            Sse sse = new Sse(this::onEvent);
            try (BufferedReader r = new BufferedReader(new InputStreamReader(c.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while (!stopped && (line = r.readLine()) != null) sse.feed(line);
            }
            throw new java.io.IOException("stream ended");
        } finally {
            c.disconnect();
        }
    }

    private void onEvent(String name, String data) {
        if (!"state".equals(name)) return;
        try {
            Notices.Result r = Notices.diff(snap, Notices.rows(data));
            snap = r.snap;
            NotificationManager nm = getSystemService(NotificationManager.class);
            for (String id : r.cleared) nm.cancel(id.hashCode());
            if (!BoardActivity.foreground) for (Notices.Notice n : r.notices) alert(nm, n);
            if (r.total != lastTotal) {
                lastTotal = r.total;
                setStatus(r.total == 0 ? "Connected" : "Connected, " + r.total + " unread");
            }
        } catch (org.json.JSONException e) {
            Log.w(TAG, "bad state event: " + e);
        }
    }

    private void alert(NotificationManager nm, Notices.Notice n) {
        Intent i = new Intent(this, BoardActivity.class).putExtra(BoardActivity.EXTRA_THREAD, n.id).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent open = PendingIntent.getActivity(this, n.id.hashCode(), i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        nm.notify(n.id.hashCode(), new Notification.Builder(this, CH_ALERTS)
                .setSmallIcon(R.drawable.ic_notify)
                .setContentTitle(n.title)
                .setContentText(n.body)
                .setContentIntent(open)
                .setAutoCancel(true)
                // thread names and counts stay off a locked screen
                .setVisibility(Notification.VISIBILITY_PRIVATE)
                .setPublicVersion(new Notification.Builder(this, CH_ALERTS)
                        .setSmallIcon(R.drawable.ic_notify)
                        .setContentTitle("Agent Hub")
                        .setContentText("New activity")
                        .build())
                .build());
    }
}
