using Microsoft.AspNetCore.TestHost;
using Microsoft.Extensions.DependencyInjection;
using Hearth.Api.Data;
using Hearth.Api.Push;
using Microsoft.AspNetCore.Hosting;
using Microsoft.AspNetCore.Mvc.Testing;

namespace Hearth.Api.Tests;

/// <summary>Runs the real app (migrations included) against a throwaway SQLite file.</summary>
public class HearthFactory : WebApplicationFactory<Program>
{
    private readonly string _dbPath = Path.Combine(Path.GetTempPath(), $"hearth-test-{Guid.NewGuid():N}.db");

    protected virtual void Configure(IWebHostBuilder builder) { }

    protected override void ConfigureWebHost(IWebHostBuilder builder)
    {
        builder.UseEnvironment("Development");
        builder.UseSetting("ConnectionStrings:Hearth", $"Data Source={_dbPath};Pooling=False");
        Configure(builder);
    }

    protected override void Dispose(bool disposing)
    {
        base.Dispose(disposing);
        foreach (var suffix in new[] { "", "-wal", "-shm" }) File.Delete(_dbPath + suffix);
    }
}

public class TailscaleFactory : HearthFactory
{
    public const string Me = "me@example.com";

    protected override void Configure(IWebHostBuilder builder)
    {
        builder.UseSetting("Auth:Mode", "Tailscale");
        builder.UseSetting("Auth:AllowedLogins:0", Me);
    }
}

/// <summary>A clock tests can set. Starts at 10 March 2027, 10:00 in India.</summary>
public sealed class TestClock : TimeProvider
{
    public DateTimeOffset Now { get; set; } = new(2027, 3, 10, 10, 0, 0, TimeSpan.FromHours(5.5));

    public override DateTimeOffset GetUtcNow() => Now.ToUniversalTime();

    public void SetDate(string date, int hour = 10) =>
        Now = new DateTimeOffset(DateOnly.Parse(date).ToDateTime(new TimeOnly(hour, 0)), TimeSpan.FromHours(5.5));
}

public class MoneyFactory : HearthFactory
{
    public TestClock Clock { get; } = new();
    public FakePushSender Push { get; } = new();

    protected override void Configure(IWebHostBuilder builder)
    {
        // The nightly timer stays off; tests call NightlyReminderService.RunOnceAsync themselves.
        builder.UseSetting("Push:NightlyEnabled", "false");
        builder.UseSetting("Push:VapidPublicKey", "BP4z9KsN6nGRTbVYI_c7VJSPQTBtkgcy27mlmlMoZIIgDll6e3vCYLocInmYWAmS6TlzAC8wEqKK6PBru3jl7A8");
        builder.UseSetting("Push:VapidPrivateKey", "yfWPiYE-n46HLnH0KqZOF1fJJU3MYrct3AELtAQ-oRw");
        builder.UseSetting("Push:Subject", "mailto:test@example.com");
        builder.ConfigureTestServices(s =>
        {
            s.AddSingleton<TimeProvider>(Clock);
            s.AddSingleton<IPushSender>(Push);
        });
    }
}

/// <summary>Records what would have been pushed; endpoints containing "gone" answer 410.</summary>
public sealed class FakePushSender : IPushSender
{
    public List<(string Endpoint, string Payload)> Sent { get; } = [];

    public Task<PushOutcome> SendAsync(PushSubscription subscription, string payloadJson, CancellationToken ct = default)
    {
        if (subscription.Endpoint.Contains("gone")) return Task.FromResult(PushOutcome.Gone);
        lock (Sent) Sent.Add((subscription.Endpoint, payloadJson));
        return Task.FromResult(PushOutcome.Ok);
    }
}
