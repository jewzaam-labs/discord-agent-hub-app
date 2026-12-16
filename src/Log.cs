namespace DiscordAgentHubApp;

/// <summary>The project logger: one line per event in %LOCALAPPDATA%\discord-agent-hub-app\app.log (rolled to app.log.1 at 1 MiB).</summary>
public static class Log
{
    static readonly object Gate = new();
    static readonly string Path_ = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData), "discord-agent-hub-app", "app.log");

    public static void Warning(string message) => Write("WARNING", message);

    /// <summary>Logs a caught exception with its context; the logger itself never throws.</summary>
    public static void Error(Exception ex, string context) => Write("ERROR", context + ": " + ex);

    static void Write(string level, string message)
    {
        try
        {
            lock (Gate)
            {
                Directory.CreateDirectory(Path.GetDirectoryName(Path_)!);
                var info = new FileInfo(Path_);
                if (info.Exists && info.Length > 1 << 20) File.Move(Path_, Path_ + ".1", true);
                File.AppendAllText(Path_, $"{DateTime.UtcNow:O} {level} {message}{Environment.NewLine}");
            }
        }
        catch (Exception ex) when (ex is IOException or UnauthorizedAccessException)
        {
            // a log that cannot be written must not take the app down
        }
    }
}
