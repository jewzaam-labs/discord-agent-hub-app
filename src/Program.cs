using System.Text.Json;

namespace DiscordAgentHubApp;

static class Program
{
    [STAThread]
    static void Main(string[] args)
    {
        ApplicationConfiguration.Initialize();
        using var mutex = new Mutex(true, @"Local\DiscordAgentHubApp", out var first);
        using var surface = new EventWaitHandle(false, EventResetMode.AutoReset, @"Local\DiscordAgentHubApp.Show");
        if (!first)
        {
            surface.Set(); // a second launch only brings the running window forward
            return;
        }
        var appData = Environment.GetFolderPath(Environment.SpecialFolder.ApplicationData);
        var url = Logic.ResolveUrl(args, ReadOrNull(Path.Combine(appData, "discord-agent-hub-app", "config.json")),
            ReadOrNull(Path.Combine(appData, "discord-agent-hub", "config.json")));
        if (url == null)
        {
            MessageBox.Show("No board URL. Pass --url <https://...> or set {\"url\": \"...\"} in %APPDATA%\\discord-agent-hub-app\\config.json.",
                "Agent Hub", MessageBoxButtons.OK, MessageBoxIcon.Error);
            return;
        }
        Application.Run(new MainForm(url, surface));
    }

    // another application's config can be locked or changing while we start: treat it as absent
    static string? ReadOrNull(string path)
    {
        try { return File.ReadAllText(path); }
        catch (Exception ex) when (ex is IOException or UnauthorizedAccessException) { return null; }
    }
}
