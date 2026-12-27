package dev.jewzaam.agenthub;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.net.Uri;
import android.net.http.SslError;
import android.os.Build;
import android.os.Bundle;
import android.util.Log;
import android.view.Gravity;
import android.view.ViewGroup;
import android.webkit.PermissionRequest;
import android.webkit.SslErrorHandler;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import org.json.JSONObject;

/** The board in a WebView, plus the one-time URL screen. Starts the connection service that raises notifications. */
public final class BoardActivity extends Activity {
    static final String EXTRA_THREAD = "thread";
    private static final int REQ_FILE = 1;
    private static final int REQ_PERMS = 2;

    /** True while the board is on screen: the service stays quiet then (the board marks threads read itself). */
    static volatile boolean foreground;

    private WebView web;
    private String origin;
    private String pendingThread;
    private boolean loaded;
    private ValueCallback<Uri[]> fileCallback;
    private PermissionRequest micRequest;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        pendingThread = getIntent().getStringExtra(EXTRA_THREAD);
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[] {Manifest.permission.POST_NOTIFICATIONS}, REQ_PERMS);
        }
        String url = Config.url(this);
        if (url == null) showSetup(null);
        else showBoard(url);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        String t = intent.getStringExtra(EXTRA_THREAD);
        if (t == null) return;
        pendingThread = t;
        if (loaded) openPending();
    }

    @Override
    protected void onResume() {
        super.onResume();
        foreground = true;
        startConnection();
    }

    /** Starts the notification service once a board URL is saved: on resume and right after the first-run setup. */
    private void startConnection() {
        if (Config.url(this) != null) startForegroundService(new Intent(this, ConnectionService.class));
    }

    @Override
    protected void onPause() {
        foreground = false;
        super.onPause();
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        if (web != null && web.canGoBack()) web.goBack();
        else moveTaskToBack(true);
    }

    private void denyMic() {
        if (micRequest != null) micRequest.deny();
        micRequest = null;
    }

    private void releaseWeb() {
        loaded = false;
        denyMic();
        if (web == null) return;
        if (web.getParent() instanceof ViewGroup) ((ViewGroup) web.getParent()).removeView(web); // destroy() wants it detached
        web.destroy();
        web = null;
    }

    private void showSetup(String error) {
        releaseWeb();
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        int pad = (int) (24 * getResources().getDisplayMetrics().density);
        box.setPadding(pad, pad, pad, pad);
        TextView label = new TextView(this);
        label.setText(error == null ? getString(R.string.board_url) : error);
        EditText field = new EditText(this);
        field.setHint("https://hub.example:8443");
        field.setSingleLine(true);
        field.setInputType(android.text.InputType.TYPE_TEXT_VARIATION_URI);
        String saved = Config.url(this);
        if (saved != null) field.setText(saved);
        Button go = new Button(this);
        go.setText(R.string.open);
        go.setOnClickListener(v -> {
            String o = Config.origin(field.getText().toString());
            if (o == null) {
                label.setText(R.string.need_https);
                return;
            }
            Config.setUrl(this, o);
            startConnection();
            showBoard(o);
        });
        box.addView(label, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        box.addView(field, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        box.addView(go, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        setContentView(box);
    }

    private void showBoard(String url) {
        origin = Config.origin(url);
        if (origin == null) {
            showSetup(getString(R.string.need_https));
            return;
        }
        releaseWeb();
        web = new WebView(this);
        WebSettings s = web.getSettings();
        // the board is a web app and needs script; navigation is limited to the board origin above
        @SuppressLint("SetJavaScriptEnabled")
        boolean js = true;
        s.setJavaScriptEnabled(js);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setMediaPlaybackRequiresUserGesture(false);
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                String u = r.getUrl().toString();
                if (Config.sameOrigin(u, origin)) return false;
                // other sites (PR links) go to the browser
                Uri uri = r.getUrl();
                if ("https".equals(uri.getScheme()) || "http".equals(uri.getScheme())) {
                    startActivity(new Intent(Intent.ACTION_VIEW, uri));
                }
                return true;
            }

            @Override
            public void onPageStarted(WebView v, String u, Bitmap icon) {
                loaded = false;
            }

            @Override
            public void onPageFinished(WebView v, String u) {
                loaded = true;
                openPending();
            }

            @Override
            public void onReceivedSslError(WebView v, SslErrorHandler h, SslError e) {
                Log.w("AgentHub", "TLS error " + e.getPrimaryError() + " for host " + Uri.parse(e.getUrl()).getHost()); // no query: it may carry session state
                h.cancel(); // never proceed: an untrusted certificate must not load
                // not from inside the WebView's own callback: showSetup destroys it
                if (Config.sameOrigin(e.getUrl(), origin)) v.post(() -> showSetup(getString(R.string.cert_not_trusted)));
            }

            @Override
            public void onReceivedError(WebView v, WebResourceRequest r, WebResourceError e) {
                // not from inside the WebView's own callback: showSetup destroys it
                if (r.isForMainFrame()) Log.w("AgentHub", "load error " + e.getErrorCode() + " " + e.getDescription() + " for host " + r.getUrl().getHost());
                if (r.isForMainFrame()) v.post(() -> showSetup(getString(R.string.cannot_reach, e.getDescription())));
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams p) {
                if (fileCallback != null) fileCallback.onReceiveValue(null);
                fileCallback = cb;
                try {
                    startActivityForResult(p.createIntent(), REQ_FILE);
                } catch (Exception e) {
                    Log.w("AgentHub", "file chooser", e);
                    fileCallback = null;
                    return false;
                }
                return true;
            }

            @Override
            public void onPermissionRequest(PermissionRequest r) {
                boolean audio = false;
                for (String res : r.getResources()) audio |= PermissionRequest.RESOURCE_AUDIO_CAPTURE.equals(res);
                if (!audio || !Config.sameOrigin(r.getOrigin().toString(), origin)) {
                    r.deny();
                    return;
                }
                if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                    r.grant(new String[] {PermissionRequest.RESOURCE_AUDIO_CAPTURE});
                } else {
                    denyMic();
                    micRequest = r;
                    requestPermissions(new String[] {Manifest.permission.RECORD_AUDIO}, REQ_PERMS + 1);
                }
            }
        });
        setContentView(web);
        web.loadUrl(origin);
    }

    private void openPending() {
        if (pendingThread == null || web == null) return;
        // the board opens it once its state has loaded; the origin check keeps the message to the board page
        web.evaluateJavascript("window.postMessage({type:'open',id:" + JSONObject.quote(pendingThread) + "},location.origin)", null);
        pendingThread = null;
    }

    @Override
    protected void onActivityResult(int req, int result, Intent data) {
        if (req != REQ_FILE || fileCallback == null) return;
        fileCallback.onReceiveValue(result == RESULT_OK ? WebChromeClient.FileChooserParams.parseResult(result, data) : null);
        fileCallback = null;
    }

    @Override
    public void onRequestPermissionsResult(int req, String[] perms, int[] results) {
        if (req == REQ_PERMS + 1 && micRequest != null) {
            if (results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) {
                micRequest.grant(new String[] {PermissionRequest.RESOURCE_AUDIO_CAPTURE});
            } else {
                micRequest.deny();
            }
            micRequest = null;
        }
    }

    @Override
    protected void onDestroy() {
        denyMic();
        if (web != null) web.destroy();
        super.onDestroy();
    }

}
