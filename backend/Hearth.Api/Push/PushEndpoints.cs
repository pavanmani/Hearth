using Hearth.Api.Api;
using Hearth.Api.Data;
using Hearth.Api.Money;
using Microsoft.EntityFrameworkCore;

namespace Hearth.Api.Push;

public sealed record SubscriptionKeys(string P256dh, string Auth);

/// <summary>The browser's PushSubscription.toJSON() shape: { endpoint, keys: { p256dh, auth } }.</summary>
public sealed record SubscribeInput(string Endpoint, SubscriptionKeys? Keys);

public sealed record UnsubscribeInput(string Endpoint);

public sealed record PushStatus(string? PublicKey, bool Configured, int Subscriptions);

/// <summary>/api/push: the VAPID public key, device subscriptions and a test send.</summary>
public static class PushEndpoints
{
    public static RouteGroupBuilder MapPush(this RouteGroupBuilder api)
    {
        var g = api.MapGroup("push").WithTags("Push").AddEndpointFilter(async (ctx, next) =>
        {
            try
            {
                return await next(ctx);
            }
            catch (BadRowException e)
            {
                return Results.Problem(e.Message, statusCode: StatusCodes.Status400BadRequest);
            }
        });

        g.MapGet("key", async (PushOptions o, HearthDb db) =>
            new PushStatus(o.Configured ? o.VapidPublicKey : null, o.Configured, await db.PushSubscriptions.CountAsync()));

        g.MapPost("subscribe", async (HearthDb db, TimeProvider time, SubscribeInput body) =>
        {
            Check(body);
            var row = await db.PushSubscriptions.FirstOrDefaultAsync(s => s.Endpoint == body.Endpoint);
            if (row is null)
            {
                row = new PushSubscription { Id = Guid.CreateVersion7(), Endpoint = body.Endpoint, CreatedAt = time.GetUtcNow() };
                db.PushSubscriptions.Add(row);
            }
            row.P256dh = body.Keys!.P256dh;
            row.Auth = body.Keys.Auth;
            await db.SaveChangesAsync();
            return Results.NoContent();
        });

        g.MapPost("unsubscribe", async (HearthDb db, UnsubscribeInput body) =>
        {
            await db.PushSubscriptions.Where(s => s.Endpoint == body.Endpoint).ExecuteDeleteAsync();
            return Results.NoContent();
        });

        // Sends tonight's message now, to every subscribed device.
        g.MapPost("test", async (PushOptions o, PushService push, MoneyService money) =>
        {
            if (!o.Configured) throw new BadRowException("Push isn't set up on the server yet: add the VAPID keys to .env (see deploy/SERVER-SETUP.md).");
            var summary = await money.DailySummaryAsync();
            return await push.SendToAllAsync(ReminderText.Title, ReminderText.Body(summary), "/money");
        });

        return api;
    }

    private static void Check(SubscribeInput s)
    {
        if (!Uri.TryCreate(s.Endpoint, UriKind.Absolute, out var uri) || uri.Scheme != "https")
            throw new BadRowException("The subscription endpoint must be an https address.");
        if (s.Keys is null) throw new BadRowException("The subscription has no keys.");
        try
        {
            if (WebPush.FromB64(s.Keys.P256dh).Length != 65 || WebPush.FromB64(s.Keys.Auth).Length != 16)
                throw new BadRowException("The subscription keys have the wrong length.");
        }
        catch (FormatException)
        {
            throw new BadRowException("The subscription keys aren't base64url.");
        }
    }
}
