using DiscordAgentHubApp;

// Dependency-free checks of the pure logic: exit code 1 on the first failure.
static void Check(bool ok, string what)
{
    if (!ok) { Console.Error.WriteLine("FAIL: " + what); Environment.Exit(1); }
}

var u = Logic.ParseUpdate("""{"type":"update","total":3,"asking":1,"notices":[{"id":"a","title":"T","body":"B"},{"title":"no id"}]}""");
Check(u is { Total: 3, Asking: 1 } && u.Notices.Count == 1 && u.Notices[0].Id == "a", "parse update");
Check(Logic.ParseUpdate("""{"type":"open"}""") == null, "other type ignored");
Check(Logic.ParseUpdate("not json") == null, "malformed ignored");
Check(Logic.ParseUpdate("""{"type":"update","total":-5}""") is { Total: 0 }, "negative total clamped");

Check(Logic.SameOrigin("https://h.example:8443/x?y", "https://h.example:8443"), "same origin");
Check(!Logic.SameOrigin("https://h.example:9443/", "https://h.example:8443"), "port differs");
Check(!Logic.SameOrigin("http://h.example:8443/", "https://h.example:8443"), "scheme differs");
Check(!Logic.SameOrigin("https://evil.example:8443/", "https://h.example:8443"), "host differs");

var hub = """{"board":{"origin":"https://hub.example:8443"}}""";
Check(Logic.ResolveUrl([], null, hub) == "https://hub.example:8443", "hub config fallback");
Check(Logic.ResolveUrl([], """{"url":"https://own.example"}""", hub) == "https://own.example", "app config wins");
Check(Logic.ResolveUrl(["--url", "https://arg.example"], """{"url":"https://own.example"}""", hub) == "https://arg.example", "arg wins");
Check(Logic.ResolveUrl(["--url", "http://remote.example"], null, null) == null, "plain http only on loopback");
Check(Logic.ResolveUrl(["--url", "http://127.0.0.1:8443"], null, null) == "http://127.0.0.1:8443", "loopback http ok");

var one = Logic.Balloon([new Notice("a", "T", "B")]);
Check(one == ("T", "B", "a"), "single balloon");
var many = Logic.Balloon([new Notice("a", "T1", "B1"), new Notice("b", "T2", "B2")]);
Check(many.Title == "Agent Hub" && many.Body == "T1: B1\nT2: B2" && many.OpenId == "a", "summary balloon");
Console.WriteLine("ok");
