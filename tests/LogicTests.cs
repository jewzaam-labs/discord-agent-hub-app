using DiscordAgentHubApp;
using FluentAssertions;
using Xunit;

namespace DiscordAgentHubApp.Tests;

public class ParseUpdateTests
{
    [Fact]
    public void ParseUpdate_ReadsTotalsAndNotices()
    {
        var u = Logic.ParseUpdate("""{"type":"update","total":3,"asking":1,"notices":[{"id":"a","title":"T","body":"B"}]}""");
        u.Should().BeEquivalentTo(new Update(3, 1, [new Notice("a", "T", "B")]));
    }

    [Fact]
    public void ParseUpdate_SkipsNoticesWithoutId()
    {
        var u = Logic.ParseUpdate("""{"type":"update","notices":[{"title":"no id"}]}""");
        u!.Notices.Should().BeEmpty();
    }

    [Fact]
    public void ParseUpdate_FallsBackToTheIdForAMissingTitle()
    {
        var u = Logic.ParseUpdate("""{"type":"update","notices":[{"id":"a","title":5}]}""");
        u!.Notices.Should().ContainSingle().Which.Should().Be(new Notice("a", "a", ""));
    }

    [Fact]
    public void ParseUpdate_IgnoresNoticesThatAreNotAnArray()
    {
        Logic.ParseUpdate("""{"type":"update","notices":"x"}""")!.Notices.Should().BeEmpty();
    }

    [Theory]
    [InlineData("""{"type":"open"}""")]
    [InlineData("[1]")]
    [InlineData("not json")]
    public void ParseUpdate_ReturnsNull_ForAnythingElse(string json) => Logic.ParseUpdate(json).Should().BeNull();

    [Fact]
    public void ParseUpdate_ReportsMalformedJson()
    {
        Exception? seen = null;
        Logic.ParseUpdate("not json", e => seen = e);
        seen.Should().NotBeNull();
    }

    [Fact]
    public void ParseUpdate_ClampsANegativeTotalToZero() =>
        Logic.ParseUpdate("""{"type":"update","total":-5}""")!.Total.Should().Be(0);
}

public class SameOriginTests
{
    [Fact]
    public void SameOrigin_IsTrue_ForAnotherPathOnTheSameOrigin() =>
        Logic.SameOrigin("https://h.example:8443/x?y", "https://h.example:8443").Should().BeTrue();

    [Theory]
    [InlineData("https://h.example:9443/")]
    [InlineData("http://h.example:8443/")]
    [InlineData("https://evil.example:8443/")]
    [InlineData("not a uri")]
    public void SameOrigin_IsFalse_WhenPortSchemeOrHostDiffers(string uri) =>
        Logic.SameOrigin(uri, "https://h.example:8443").Should().BeFalse();
}

public class ResolveUrlTests
{
    const string Hub = """{"board":{"origin":"https://hub.example:8443"}}""";

    [Fact]
    public void ResolveUrl_FallsBackToTheHubConfig() =>
        Logic.ResolveUrl([], null, Hub).Should().Be("https://hub.example:8443");

    [Fact]
    public void ResolveUrl_PrefersTheAppConfigOverTheHubConfig() =>
        Logic.ResolveUrl([], """{"url":"https://own.example"}""", Hub).Should().Be("https://own.example");

    [Fact]
    public void ResolveUrl_PrefersTheArgumentOverTheConfigs() =>
        Logic.ResolveUrl(["--url", "https://arg.example"], """{"url":"https://own.example"}""", Hub).Should().Be("https://arg.example");

    [Fact]
    public void ResolveUrl_IgnoresAUrlArgumentWithoutAValue() =>
        Logic.ResolveUrl(["--url"], null, Hub).Should().Be("https://hub.example:8443");

    [Fact]
    public void ResolveUrl_RefusesPlainHttpOffLoopback() =>
        Logic.ResolveUrl(["--url", "http://remote.example"], null, null).Should().BeNull();

    [Fact]
    public void ResolveUrl_AllowsPlainHttpOnLoopback() =>
        Logic.ResolveUrl(["--url", "http://127.0.0.1:8443"], null, null).Should().Be("http://127.0.0.1:8443");

    [Fact]
    public void ResolveUrl_ReportsMalformedConfigAndFallsThrough()
    {
        var seen = new List<Exception>();
        Logic.ResolveUrl([], "{broken", Hub, seen.Add).Should().Be("https://hub.example:8443");
        seen.Should().ContainSingle();
    }

    [Fact]
    public void ResolveUrl_RefusesAHubConfigWithPlainHttpOffLoopback() =>
        Logic.ResolveUrl([], null, """{"board":{"origin":"http://remote.example"}}""").Should().BeNull();
}

public class BalloonTests
{
    [Fact]
    public void Balloon_ShowsASingleNoticeAsIs() =>
        Logic.Balloon([new Notice("a", "T", "B")]).Should().Be(("T", "B", "a"));

    [Fact]
    public void Balloon_SummarisesSeveralNoticesAndOpensTheFirst()
    {
        var b = Logic.Balloon([new Notice("a", "T1", "B1"), new Notice("b", "T2", "B2")]);
        b.Should().Be(("Agent Hub", "T1: B1\nT2: B2", "a"));
    }

    [Fact]
    public void Balloon_ListsAtMostFourNotices()
    {
        var many = Enumerable.Range(1, 6).Select(i => new Notice("n" + i, "T" + i, "B")).ToList();
        Logic.Balloon(many).Body.Split('\n').Should().HaveCount(4);
    }
}

public class ReadOrNullTests
{
    [Fact]
    public void ReadOrNull_ReturnsNullWithoutReportingForAMissingFile()
    {
        var errors = new List<Exception>();
        Logic.ReadOrNull(Path.Combine(Path.GetTempPath(), Guid.NewGuid().ToString("N"), "config.json"), errors.Add).Should().BeNull();
        errors.Should().BeEmpty();
    }

    [Fact]
    public void ReadOrNull_ReportsALockedFile()
    {
        var f = Path.Combine(Path.GetTempPath(), Guid.NewGuid().ToString("N") + ".json");
        var errors = new List<Exception>();
        try
        {
            using (new FileStream(f, FileMode.Create, FileAccess.ReadWrite, FileShare.None))
                Logic.ReadOrNull(f, errors.Add).Should().BeNull();
            errors.Should().ContainSingle();
        }
        finally { File.Delete(f); }
    }

    [Fact]
    public void ReadOrNull_ReadsAnExistingFile()
    {
        var f = Path.Combine(Path.GetTempPath(), Guid.NewGuid().ToString("N") + ".json");
        File.WriteAllText(f, "{}");
        try { Logic.ReadOrNull(f).Should().Be("{}"); } finally { File.Delete(f); }
    }
}
