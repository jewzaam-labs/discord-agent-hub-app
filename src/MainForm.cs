using System.Diagnostics;
using Microsoft.Web.WebView2.Core;
using Microsoft.Web.WebView2.WinForms;
using Microsoft.Win32;

namespace DiscordAgentHubApp;

sealed class MainForm : Form
{
    const string RunKey = @"Software\Microsoft\Windows\CurrentVersion\Run";
    const string RunName = "DiscordAgentHubApp";
    const string Title = "Agent Hub";

    readonly string _url;
    readonly WebView2 _web = new() { Dock = DockStyle.Fill };
    readonly NotifyIcon _tray = new() { Visible = true };
    readonly ToolStripMenuItem _autostart = new("Start with Windows") { CheckOnClick = true };
    string _openId = "main";
    bool _quit;

    public MainForm(string url, EventWaitHandle surface)
    {
        _url = url;
        Text = Title;
        Size = new Size(1280, 820);
        StartPosition = FormStartPosition.CenterScreen;
        Controls.Add(_web);
        SetBadge(0, 0);

        var menu = new ContextMenuStrip();
        menu.Items.Add("Show", null, (_, _) => Surface());
        _autostart.Checked = IsAutostart();
        _autostart.Click += (_, _) => { SetAutostart(_autostart.Checked); _autostart.Checked = IsAutostart(); }; // show what the registry holds, not what was clicked
        menu.Items.Add(_autostart);
        menu.Items.Add("Quit", null, (_, _) => { _quit = true; Close(); });
        _tray.ContextMenuStrip = menu;
        _tray.MouseClick += (_, e) => { if (e.Button == MouseButtons.Left) { if (Visible && WindowState != FormWindowState.Minimized) Hide(); else Surface(); } };
        _tray.BalloonTipClicked += (_, _) => { Surface(); Open(_openId); };

        var waiter = new System.Windows.Forms.Timer { Interval = 300 };
        waiter.Tick += (_, _) => { if (surface.WaitOne(0)) Surface(); };
        waiter.Start();

        Load += async (_, _) =>
        {
            try { await InitWeb(); }
            catch (Exception ex)
            {
                Log.Error(ex, "WebView2 init");
                // fresh machines often lack the WebView2 runtime: say so instead of leaving a tray icon with an empty window
                MessageBox.Show("The board window could not start: " + ex.Message, Title, MessageBoxButtons.OK, MessageBoxIcon.Error);
                _quit = true;
                Close();
            }
        };
    }

    async Task InitWeb()
    {
        var data = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData), "discord-agent-hub-app", "webview");
        var env = await CoreWebView2Environment.CreateAsync(null, data);
        await _web.EnsureCoreWebView2Async(env);
        var core = _web.CoreWebView2;
        core.NavigationStarting += (_, e) =>
        {
            if (Logic.SameOrigin(e.Uri, _url)) return;
            e.Cancel = true;
            External(e.Uri);
        };
        core.NewWindowRequested += (_, e) =>
        {
            e.Handled = true;
            if (Logic.SameOrigin(e.Uri, _url)) core.Navigate(e.Uri); else External(e.Uri);
        };
        core.WebMessageReceived += (_, e) =>
        {
            if (!Logic.SameOrigin(e.Source, _url)) return;
            var u = Logic.ParseUpdate(e.WebMessageAsJson, ex => Log.Error(ex, "malformed board message"));
            if (u != null) Apply(u);
        };
        core.Navigate(_url);
    }

    void Apply(Update u)
    {
        SetBadge(u.Total, u.Asking);
        if (u.Notices.Count == 0) return;
        var (title, body, id) = Logic.Balloon(u.Notices);
        _openId = id;
        _tray.ShowBalloonTip(8000, title, body, ToolTipIcon.Info);
    }

    void SetBadge(int total, int asking)
    {
        var old = _tray.Icon;
        _tray.Icon = Badge.Make(total, asking);
        old?.Dispose();
        var text = asking > 0 ? $"{asking} waiting for you, {total} unread" : total > 0 ? $"{total} unread" : "Nothing new";
        _tray.Text = $"{Title}: {text}";
        Text = total > 0 || asking > 0 ? $"({total}{(asking > 0 ? "?" : "")}) {Title}" : Title;
        Icon = _tray.Icon;
    }

    void Open(string id)
    {
        // JSON string literal: the id comes from the board itself, but it is posted as data, never as script
        _web.CoreWebView2?.PostWebMessageAsJson(System.Text.Json.JsonSerializer.Serialize(new { type = "open", id }));
    }

    void Surface()
    {
        Show();
        if (WindowState == FormWindowState.Minimized) WindowState = FormWindowState.Normal;
        Activate();
    }

    static void External(string uri)
    {
        if (Uri.TryCreate(uri, UriKind.Absolute, out var u) && (u.Scheme == "http" || u.Scheme == "https"))
        {
            try { Process.Start(new ProcessStartInfo(u.AbsoluteUri) { UseShellExecute = true }); }
            catch (System.ComponentModel.Win32Exception ex) { Log.Error(ex, "open link"); } // no default browser: the link does nothing
        }
    }

    static bool IsAutostart()
    {
        using var k = Registry.CurrentUser.OpenSubKey(RunKey);
        return k?.GetValue(RunName) != null;
    }

    static void SetAutostart(bool on)
    {
        try
        {
            using var k = Registry.CurrentUser.CreateSubKey(RunKey, true);
            if (on) k.SetValue(RunName, $"\"{Environment.ProcessPath}\"");
            else k.DeleteValue(RunName, false);
        }
        catch (Exception ex) when (ex is UnauthorizedAccessException or System.Security.SecurityException)
        {
            Log.Error(ex, "startup entry");
            MessageBox.Show("Could not change the startup entry: " + ex.Message, Title, MessageBoxButtons.OK, MessageBoxIcon.Warning);
        }
    }

    protected override void OnFormClosing(FormClosingEventArgs e)
    {
        if (!_quit && e.CloseReason == CloseReason.UserClosing)
        {
            e.Cancel = true;
            Hide(); // keep running in the tray so toasts continue
            return;
        }
        _tray.Visible = false;
        base.OnFormClosing(e);
    }
}
