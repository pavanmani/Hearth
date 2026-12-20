using Scalar.AspNetCore;
using Hearth.Api.Api;
using Hearth.Api.Auth;
using Hearth.Api.Data;
using Hearth.Api.Money;
using Hearth.Api.Push;
using Microsoft.EntityFrameworkCore;
using Microsoft.Extensions.DependencyInjection.Extensions;

// One-off: `dotnet Hearth.Api.dll generate-vapid-keys` prints a key pair for push notifications (.env).
if (args is ["generate-vapid-keys"])
{
    var (publicKey, privateKey) = WebPush.GenerateVapidKeys();
    Console.WriteLine($"HEARTH_VAPID_PUBLIC={publicKey}\nHEARTH_VAPID_PRIVATE={privateKey}");
    return;
}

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

// Money: rules run here, not in the client (docs/MONEY-PLAN.md). TimeProvider is replaceable in tests.
builder.Services.TryAddSingleton(TimeProvider.System);
builder.Services.AddSingleton<MoneyClock>();
builder.Services.AddScoped<MoneyService>();

// Push notifications: the nightly "settle your money" reminder (Push/). Keys come from Push:* settings.
builder.Services.AddSingleton(config.GetSection("Push").Get<PushOptions>() ?? new PushOptions());
builder.Services.AddHttpClient<IPushSender, WebPushSender>();
builder.Services.AddScoped<PushService>();
if (config.GetValue("Push:NightlyEnabled", true)) builder.Services.AddHostedService<NightlyReminderService>();

// OpenAPI description of the API at /api/openapi/v1.json, for generating clients (e.g. a native app).
builder.Services.AddOpenApi();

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
    await MoneySeeder.SeedAsync(db, scope.ServiceProvider.GetRequiredService<TimeProvider>());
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
api.MapMoney();
api.MapPush();
api.MapOpenApi("/openapi/{documentName}.json");
// Browsable API reference at /api/docs (same login rule as the rest of /api).
api.MapScalarApiReference("/docs", o => o
    .WithTitle("API reference")
    .WithOpenApiRoutePattern("/api/openapi/{documentName}.json")
    .HideDeveloperTools()   // no promo popup, SDK/deploy buttons
    .DisableAgent()         // no "Ask AI" (sends the spec to Scalar's service)
    .DisableMcp());

// Unknown /api paths are 404s; every other path is a client-side route of the SPA.
app.MapFallback("/api/{**rest}", () => Results.NotFound());
app.MapFallbackToFile("index.html", new StaticFileOptions
{
    OnPrepareResponse = ctx => ctx.Context.Response.Headers.CacheControl = "no-cache",
});

app.Run();

public partial class Program;
