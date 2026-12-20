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
