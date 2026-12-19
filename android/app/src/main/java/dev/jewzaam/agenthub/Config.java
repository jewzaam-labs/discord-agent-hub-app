package dev.jewzaam.agenthub;

import android.content.Context;
import android.content.SharedPreferences;
import java.net.URI;

/** The one setting: the board URL. */
final class Config {
    private Config() {}

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("agenthub", Context.MODE_PRIVATE);
    }

    static String url(Context c) {
        return prefs(c).getString("url", null);
    }

    static void setUrl(Context c, String url) {
        prefs(c).edit().putString("url", url).apply();
    }

    /** The board origin (scheme, host and port) of a URL, or null unless it is an https URL. */
    static String origin(String url) {
        try {
            URI u = new URI(url.trim());
            if (!"https".equals(u.getScheme()) || u.getHost() == null) return null;
            return "https://" + u.getHost() + (u.getPort() > 0 ? ":" + u.getPort() : "");
        } catch (Exception e) {
            return null;
        }
    }

    static boolean sameOrigin(String url, String origin) {
        String o = origin(url);
        return o != null && o.equalsIgnoreCase(origin);
    }
}
