using Hearth.Api.Api;
using Hearth.Api.Auth;
using Hearth.Api.Data;
using Microsoft.EntityFrameworkCore;

var builder = WebApplication.CreateBuilder(args);
var config = builder.Configuration;

// Database. Only SQLite for now; the model avoids provider-specific features so PostgreSQL
// (Npgsql) can be added as another case with its own migrations.
var provider = config["Database:Provider"] ?? "Sqlite";
var connection = config.GetConnectionString("Hearth") ?? "Data Source=hearth.db";
builder.Services.AddDbContext<HearthDb>(o => _ = provider switch
{
    "Sqlite" => o.UseSqlite(connection),
    _ => throw new InvalidOperationException($"Unsupported Database:Provider '{provider}'."),
});

builder.Services.ConfigureHttpJsonOptions(o => Json.Configure(o.SerializerOptions));

// Auth. "None": open to anything that can reach the port (dev, or trusting the network alone).
// "Tailscale": only the logins in Auth:AllowedLogins, identified by `tailscale serve`.
var authMode = config["Auth:Mode"] ?? "None";
var requireAuth = authMode switch
{
    "None" => false,
    "Tailscale" => true,
    _ => throw new InvalidOperationException($"Unsupported Auth:Mode '{authMode}'."),
};
if (requireAuth)
{
    var allowed = config.GetSection("Auth:AllowedLogins").Get<string[]>() ?? [];
    if (allowed.Length == 0) throw new InvalidOperationException("Auth:Mode is Tailscale but Auth:AllowedLogins is empty.");
    builder.Services.AddAuthentication(TailscaleAuthHandler.SchemeName)
        .AddScheme<TailscaleAuthOptions, TailscaleAuthHandler>(TailscaleAuthHandler.SchemeName, o => o.AllowedLogins = allowed);
    builder.Services.AddAuthorization();
}

var app = builder.Build();

using (var scope = app.Services.CreateScope())
{
    var db = scope.ServiceProvider.GetRequiredService<HearthDb>();
    db.Database.Migrate();
    // Write-ahead logging: readers don't block the writer, and backups can run while it's live.
    if (db.Database.IsSqlite()) db.Database.ExecuteSqlRaw("PRAGMA journal_mode=WAL;");
}

// The built frontend (frontend/dist copied to wwwroot). Hashed assets are cached forever;
// the HTML, service worker and manifest must be revalidated so app updates reach the phone.
app.UseDefaultFiles();
app.UseStaticFiles(new StaticFileOptions
{
    OnPrepareResponse = ctx => ctx.Context.Response.Headers.CacheControl =
        ctx.Context.Request.Path.StartsWithSegments("/assets") ? "public, max-age=31536000, immutable" : "no-cache",
});

if (requireAuth)
{
    app.UseAuthentication();
    app.UseAuthorization();
}

app.MapGet("/api/health", () => Results.Ok(new { status = "ok" }));

var api = app.MapGroup("/api");
if (requireAuth) api.RequireAuthorization();
api.MapTables();

// Unknown /api paths are 404s; every other path is a client-side route of the SPA.
app.MapFallback("/api/{**rest}", () => Results.NotFound());
app.MapFallbackToFile("index.html", new StaticFileOptions
{
    OnPrepareResponse = ctx => ctx.Context.Response.Headers.CacheControl = "no-cache",
});

app.Run();

public partial class Program;
