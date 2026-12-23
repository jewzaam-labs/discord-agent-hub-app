using System.Text.Json;

namespace DiscordAgentHubApp;

public sealed record Notice(string Id, string Title, string Body);

public sealed record Update(int Total, int Asking, IReadOnlyList<Notice> Notices);

/// <summary>Pure logic: no UI, covered by tests/.</summary>
public static class Logic
{
    /// <summary>Parses the board's {type:'update'} message; null for anything else or malformed input.</summary>
    public static Update? ParseUpdate(string json, Action<Exception>? onError = null)
    {
        try
        {
            using var doc = JsonDocument.Parse(json);
            var r = doc.RootElement;
            if (r.ValueKind != JsonValueKind.Object || Str(r, "type") != "update") return null;
            var notices = new List<Notice>();
            if (r.TryGetProperty("notices", out var arr) && arr.ValueKind == JsonValueKind.Array)
                foreach (var n in arr.EnumerateArray())
                {
                    var id = Str(n, "id");
                    if (id != null) notices.Add(new Notice(id, Str(n, "title") ?? id, Str(n, "body") ?? ""));
                }
            return new Update(Int(r, "total"), Int(r, "asking"), notices);
        }
        catch (JsonException ex) { onError?.Invoke(ex); return null; }
    }

    /// <summary>File text, or null when the file is absent (expected) or unreadable (logged through <paramref name="onError"/>).
    /// Another application's config can be locked or changing while we start: treat it as absent.</summary>
    public static string? ReadOrNull(string path, Action<Exception>? onError = null)
    {
        try { return File.ReadAllText(path); }
        catch (Exception ex) when (ex is FileNotFoundException or DirectoryNotFoundException) { return null; }
        catch (Exception ex) when (ex is IOException or UnauthorizedAccessException) { onError?.Invoke(ex); return null; }
    }

    static string? Str(JsonElement e, string name) =>
        e.ValueKind == JsonValueKind.Object && e.TryGetProperty(name, out var v) && v.ValueKind == JsonValueKind.String ? v.GetString() : null;

    static int Int(JsonElement e, string name) =>
        e.TryGetProperty(name, out var v) && v.ValueKind == JsonValueKind.Number && v.TryGetInt32(out var i) ? Math.Max(0, i) : 0;

    /// <summary>True when <paramref name="uri"/> belongs to the board origin (scheme, host and port).</summary>
    public static bool SameOrigin(string uri, string origin) =>
        Uri.TryCreate(uri, UriKind.Absolute, out var a) && Uri.TryCreate(origin, UriKind.Absolute, out var b) &&
        a.Scheme == b.Scheme && string.Equals(a.Host, b.Host, StringComparison.OrdinalIgnoreCase) && a.Port == b.Port;

    /// <summary>Board URL: a --url argument, else config.json "url", else the hub's own config (board.origin). Null if none.</summary>
    public static string? ResolveUrl(string[] args, string? appConfigJson, string? hubConfigJson, Action<Exception>? onError = null)
    {
        var i = Array.IndexOf(args, "--url");
        if (i >= 0 && i + 1 < args.Length) return Valid(args[i + 1]);
        return Valid(Read(appConfigJson, onError, "url")) ?? Valid(Read(hubConfigJson, onError, "board", "origin"));
    }

    static string? Valid(string? s) => s != null && Uri.TryCreate(s, UriKind.Absolute, out var u) && (u.Scheme == "https" || (u.Scheme == "http" && u.IsLoopback)) ? s : null;

    static string? Read(string? json, Action<Exception>? onError, params string[] path)
    {
        if (json == null) return null;
        try
        {
            using var doc = JsonDocument.Parse(json);
            var e = doc.RootElement;
            foreach (var p in path)
                if (e.ValueKind != JsonValueKind.Object || !e.TryGetProperty(p, out e)) return null;
            return e.ValueKind == JsonValueKind.String ? e.GetString() : null;
        }
        catch (JsonException ex) { onError?.Invoke(ex); return null; }
    }

    /// <summary>Balloon text for the notices of one update: one notice as is, several summarised.</summary>
    public static (string Title, string Body, string OpenId) Balloon(IReadOnlyList<Notice> notices) =>
        notices.Count == 1
            ? (notices[0].Title, notices[0].Body, notices[0].Id)
            : ("Agent Hub", string.Join("\n", notices.Take(4).Select(n => n.Title + ": " + n.Body)), notices[0].Id);
}
