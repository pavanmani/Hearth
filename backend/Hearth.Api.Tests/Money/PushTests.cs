using System.Net;
using System.Net.Http.Json;
using System.Text.Json.Nodes;
using Hearth.Api.Data;
using Hearth.Api.Push;
using Microsoft.EntityFrameworkCore;
using Microsoft.Extensions.DependencyInjection;

namespace Hearth.Api.Tests.Money;

public class ReminderTextTests
{
    [Fact]
    public void Body_sums_up_the_day()
    {
        Assert.Equal("Today: ₹1,240 in 4 entries · 2 to confirm · Rent due tomorrow",
            ReminderText.Body(new DailySummary(1_240_00, 4, 2, 0, ["Rent"])));
        Assert.Equal("Nothing logged today. Anything to add? · 1 bill overdue · Phone and Wi-Fi due tomorrow",
            ReminderText.Body(new DailySummary(0, 0, 0, 1, ["Phone", "Wi-Fi"])));
        Assert.Equal("Today: 1 entry · 3 bills due tomorrow", ReminderText.Body(new DailySummary(0, 1, 0, 0, ["A", "B", "C"])));
    }
}

/// <summary>Push routes and the nightly reminder, with a fake sender. Own factory: these tests change the profile and subscriptions.</summary>
public class PushTests : IClassFixture<PushTests.Factory>
{
    public class Factory : MoneyFactory;

    private const string P256dh = "BCVxsr7N_eNgVRqvHtD0zTZsEc6-VV-JvLexhqUzORcxaOzi6-AYWXvTBHm4bjyPjs7Vd8pZGH6SRpkNtoIAiw4";
    private const string AuthKey = "BTBZMqHH6r4Tts7J_aSIgg";
    private readonly Factory _factory;
    private readonly HttpClient _http;

    public PushTests(Factory factory)
    {
        _factory = factory;
        _http = factory.CreateClient();
    }

    private Task<HttpResponseMessage> Subscribe(string endpoint) =>
        _http.PostAsJsonAsync("/api/push/subscribe", new { endpoint, keys = new { p256dh = P256dh, auth = AuthKey } });

    private async Task<bool> RunNightly()
    {
        using var scope = _factory.Services.CreateScope();
        return await NightlyReminderService.RunOnceAsync(scope.ServiceProvider);
    }

    [Fact]
    public async Task Subscriptions_and_the_nightly_reminder()
    {
        var key = (await _http.GetFromJsonAsync<JsonNode>("/api/push/key"))!;
        Assert.True(key["configured"]!.GetValue<bool>());
        Assert.StartsWith("BP4z", key["public_key"]!.GetValue<string>());

        Assert.Equal(HttpStatusCode.BadRequest, (await _http.PostAsJsonAsync("/api/push/subscribe", new { endpoint = "http://insecure.example", keys = new { p256dh = P256dh, auth = AuthKey } })).StatusCode);
        Assert.Equal(HttpStatusCode.BadRequest, (await _http.PostAsJsonAsync("/api/push/subscribe", new { endpoint = "https://push.example/x", keys = new { p256dh = "abc", auth = AuthKey } })).StatusCode);
        Assert.Equal(HttpStatusCode.NoContent, (await Subscribe("https://push.example/phone")).StatusCode);
        Assert.Equal(HttpStatusCode.NoContent, (await Subscribe("https://push.example/phone")).StatusCode); // same device again: one row
        Assert.Equal(HttpStatusCode.NoContent, (await Subscribe("https://push.example/gone-laptop")).StatusCode);
        Assert.Equal(2, (await _http.GetFromJsonAsync<JsonNode>("/api/push/key"))!["subscriptions"]!.GetValue<int>());

        // No profile yet: nothing to read the time from.
        _factory.Clock.SetDate("2027-03-10", hour: 22);
        Assert.False(await RunNightly());
        await _http.PostAsJsonAsync("/api/profiles", new[] { new { } });

        _factory.Clock.SetDate("2027-03-10", hour: 21);
        Assert.False(await RunNightly());                   // before 21:30
        _factory.Clock.Now = _factory.Clock.Now.AddMinutes(30);
        Assert.True(await RunNightly());                    // 21:30
        Assert.False(await RunNightly());                   // already sent today (also after a restart: it's stored)

        var sent = Assert.Single(_factory.Push.Sent);
        Assert.Equal("https://push.example/phone", sent.Endpoint);
        var payload = JsonNode.Parse(sent.Payload)!;
        Assert.Equal(("Settle today's money", "/money"), (payload["title"]!.GetValue<string>(), payload["url"]!.GetValue<string>()));
        Assert.StartsWith("Nothing logged today", payload["body"]!.GetValue<string>());

        using (var scope = _factory.Services.CreateScope())
        {
            var db = scope.ServiceProvider.GetRequiredService<HearthDb>();
            Assert.Equal(["https://push.example/phone"], await db.PushSubscriptions.Select(s => s.Endpoint).ToListAsync()); // the 410 one is gone
            Assert.Equal(DateOnly.Parse("2027-03-10"), (await db.Profiles.SingleAsync()).MoneyReminderSentOn);
        }

        _factory.Clock.SetDate("2027-03-11", hour: 23);
        Assert.True(await RunNightly());                    // the next night
        var profileId = (await _http.GetFromJsonAsync<JsonArray>("/api/profiles"))![0]!["id"]!.GetValue<string>();
        await _http.PatchAsJsonAsync($"/api/profiles/{profileId}", new { money_reminder_enabled = false });
        _factory.Clock.SetDate("2027-03-12", hour: 23);
        Assert.False(await RunNightly());                   // switched off

        var test = (await (await _http.PostAsync("/api/push/test", null)).Content.ReadFromJsonAsync<JsonNode>())!;
        Assert.Equal(1, test["sent"]!.GetValue<int>());
        Assert.Equal(HttpStatusCode.NoContent, (await _http.PostAsJsonAsync("/api/push/unsubscribe", new { endpoint = "https://push.example/phone" })).StatusCode);
        Assert.Equal(0, (await _http.GetFromJsonAsync<JsonNode>("/api/push/key"))!["subscriptions"]!.GetValue<int>());
    }
}
