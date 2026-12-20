using System.Net;
using System.Net.Http.Headers;
using System.Text;
using System.Text.Json;
using Hearth.Api.Data;
using Microsoft.EntityFrameworkCore;

namespace Hearth.Api.Push;

/// <summary>VAPID keys and contact, from configuration (Push:VapidPublicKey, Push:VapidPrivateKey, Push:Subject).</summary>
public sealed class PushOptions
{
    public string? VapidPublicKey { get; set; }
    public string? VapidPrivateKey { get; set; }
    /// <summary>A mailto: or https: contact the push service can reach the sender at.</summary>
    public string? Subject { get; set; }

    public bool Configured => !string.IsNullOrWhiteSpace(VapidPublicKey) && !string.IsNullOrWhiteSpace(VapidPrivateKey) && !string.IsNullOrWhiteSpace(Subject);
}

public enum PushOutcome { Ok, Gone, Failed }

/// <summary>Delivers one encrypted message to one subscription. Replaced by a fake in tests.</summary>
public interface IPushSender
{
    Task<PushOutcome> SendAsync(PushSubscription subscription, string payloadJson, CancellationToken ct = default);
}

public sealed class WebPushSender(HttpClient http, PushOptions options, TimeProvider time, ILogger<WebPushSender> log) : IPushSender
{
    public async Task<PushOutcome> SendAsync(PushSubscription subscription, string payloadJson, CancellationToken ct = default)
    {
        if (!options.Configured) throw new InvalidOperationException("Push isn't set up: add the VAPID keys and subject.");
        var body = WebPush.Encrypt(Encoding.UTF8.GetBytes(payloadJson), WebPush.FromB64(subscription.P256dh), WebPush.FromB64(subscription.Auth));
        using var req = new HttpRequestMessage(HttpMethod.Post, subscription.Endpoint) { Content = new ByteArrayContent(body) };
        req.Content.Headers.ContentType = new MediaTypeHeaderValue("application/octet-stream");
        req.Content.Headers.ContentEncoding.Add("aes128gcm");
        req.Headers.TryAddWithoutValidation("TTL", "43200"); // keep for 12 hours if the phone is offline
        req.Headers.TryAddWithoutValidation("Urgency", "normal");
        req.Headers.TryAddWithoutValidation("Authorization", WebPush.VapidAuthorization(
            subscription.Endpoint, options.Subject!, WebPush.FromB64(options.VapidPublicKey!), WebPush.FromB64(options.VapidPrivateKey!), time.GetUtcNow()));
        try
        {
            using var res = await http.SendAsync(req, ct);
            if (res.IsSuccessStatusCode) return PushOutcome.Ok;
            if (res.StatusCode is HttpStatusCode.NotFound or HttpStatusCode.Gone) return PushOutcome.Gone;
            log.LogWarning("Push to {Host} failed: {Status} {Body}", new Uri(subscription.Endpoint).Host, (int)res.StatusCode, await res.Content.ReadAsStringAsync(ct));
            return PushOutcome.Failed;
        }
        catch (HttpRequestException e)
        {
            log.LogWarning(e, "Push to {Host} failed", new Uri(subscription.Endpoint).Host);
            return PushOutcome.Failed;
        }
    }
}

public sealed record PushResult(int Sent, int Removed, int Failed);

/// <summary>Sends one message to every subscribed device, dropping subscriptions the push service says are gone.</summary>
public sealed class PushService(HearthDb db, IPushSender sender, TimeProvider time)
{
    public async Task<PushResult> SendToAllAsync(string title, string body, string url, CancellationToken ct = default)
    {
        var payload = JsonSerializer.Serialize(new { title, body, url });
        int sent = 0, removed = 0, failed = 0;
        foreach (var sub in await db.PushSubscriptions.ToListAsync(ct))
        {
            switch (await sender.SendAsync(sub, payload, ct))
            {
                case PushOutcome.Ok:
                    sub.LastOkAt = time.GetUtcNow();
                    sent++;
                    break;
                case PushOutcome.Gone:
                    db.PushSubscriptions.Remove(sub);
                    removed++;
                    break;
                default:
                    failed++;
                    break;
            }
        }
        await db.SaveChangesAsync(ct);
        return new PushResult(sent, removed, failed);
    }
}
