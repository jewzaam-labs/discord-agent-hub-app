using System.Text.Json;

namespace DiscordAgentHubApp;

static class Program
{
    [STAThread]
    static int Main(string[] args)
    {
        ApplicationConfiguration.Initialize();
        // fatal failures leave a trace in app.log, then the process ends
        Application.ThreadException += (_, e) => { Log.Error(e.Exception, "unhandled UI exception"); Environment.Exit(1); };
        AppDomain.CurrentDomain.UnhandledException += (_, e) => Log.Error(e.ExceptionObject as Exception ?? new InvalidOperationException(e.ExceptionObject?.ToString()), "unhandled exception");
        using var mutex = new Mutex(true, @"Local\DiscordAgentHubApp", out var first);
        using var surface = new EventWaitHandle(false, EventResetMode.AutoReset, @"Local\DiscordAgentHubApp.Show");
        if (!first)
        {
            surface.Set(); // a second launch only brings the running window forward
            return 0;
        }
        var appData = Environment.GetFolderPath(Environment.SpecialFolder.ApplicationData);
        Action<Exception> readError = ex => Log.Error(ex, "cannot read config.json");
        var url = Logic.ResolveUrl(args, Logic.ReadOrNull(Path.Combine(appData, "discord-agent-hub-app", "config.json"), readError),
            Logic.ReadOrNull(Path.Combine(appData, "discord-agent-hub", "config.json"), readError),
            ex => Log.Error(ex, "malformed config.json"));
        if (url == null)
        {
            MessageBox.Show("No board URL. Pass --url <https://...> or set {\"url\": \"...\"} in %APPDATA%\\discord-agent-hub-app\\config.json.",
                "Agent Hub", MessageBoxButtons.OK, MessageBoxIcon.Error);
            return 1;
        }
        Application.Run(new MainForm(url, surface));
        return 0;
    }
}
