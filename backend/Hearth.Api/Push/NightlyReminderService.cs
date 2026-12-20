using Hearth.Api.Data;
using Hearth.Api.Money;
using Microsoft.EntityFrameworkCore;

namespace Hearth.Api.Push;

/// <summary>What the nightly reminder reports about the day.</summary>
public sealed record DailySummary(long SpendPaise, int EntriesToday, int Unconfirmed, int Overdue, IReadOnlyList<string> DueTomorrow);

public static class ReminderText
{
    public const string Title = "Settle today's money";

    /// <summary>"Today: ₹1,240 in 4 entries · 2 to confirm · Rent due tomorrow", or a nudge when nothing was logged.</summary>
    public static string Body(DailySummary s)
    {
        var parts = new List<string>
        {
            s.EntriesToday == 0 ? "Nothing logged today. Anything to add?"
            : s.SpendPaise > 0 ? $"Today: {Rupees.Format(s.SpendPaise)} in {Count(s.EntriesToday, "entry", "entries")}"
            : $"Today: {Count(s.EntriesToday, "entry", "entries")}",
        };
        if (s.Unconfirmed > 0) parts.Add($"{s.Unconfirmed} to confirm");
        if (s.Overdue > 0) parts.Add($"{Count(s.Overdue, "bill", "bills")} overdue");
        if (s.DueTomorrow.Count is > 0 and <= 2) parts.Add($"{string.Join(" and ", s.DueTomorrow)} due tomorrow");
        else if (s.DueTomorrow.Count > 2) parts.Add($"{s.DueTomorrow.Count} bills due tomorrow");
        return string.Join(" · ", parts);
    }

    private static string Count(int n, string one, string many) => $"{n} {(n == 1 ? one : many)}";
}

/// <summary>
/// Sends the "settle your money" push once a night at the profile's time (default 21:30, in the
/// Reminders:TimeZone zone), every night while it's switched on. money_reminder_sent_on stops a
/// restart from sending it twice. If the server was down at that time, it goes out when it starts,
/// as long as it's still the same day.
/// </summary>
public sealed class NightlyReminderService(IServiceScopeFactory scopes, TimeProvider time, ILogger<NightlyReminderService> log) : BackgroundService
{
    protected override async Task ExecuteAsync(CancellationToken stoppingToken)
    {
        using var timer = new PeriodicTimer(TimeSpan.FromMinutes(1), time);
        do
        {
            try
            {
                using var scope = scopes.CreateScope();
                await RunOnceAsync(scope.ServiceProvider, stoppingToken);
            }
            catch (Exception e) when (e is not OperationCanceledException)
            {
                log.LogError(e, "Nightly reminder failed");
            }
        } while (await timer.WaitForNextTickAsync(stoppingToken));
    }

    /// <summary>Sends the reminder if it's due now; returns whether it did. Called every minute, and directly by tests.</summary>
    public static async Task<bool> RunOnceAsync(IServiceProvider services, CancellationToken ct = default)
    {
        var db = services.GetRequiredService<HearthDb>();
        var clock = services.GetRequiredService<MoneyClock>();
        var profile = await db.Profiles.FirstOrDefaultAsync(ct);
        if (profile is not { MoneyReminderEnabled: true }) return false;
        var now = clock.Now;
        var today = DateOnly.FromDateTime(now.DateTime);
        if (TimeOnly.FromDateTime(now.DateTime) < profile.MoneyReminderTime || profile.MoneyReminderSentOn == today) return false;
        if (!await db.PushSubscriptions.AnyAsync(ct)) return false;

        var summary = await services.GetRequiredService<MoneyService>().DailySummaryAsync();
        await services.GetRequiredService<PushService>().SendToAllAsync(ReminderText.Title, ReminderText.Body(summary), "/money", ct);
        profile.MoneyReminderSentOn = today;
        await db.SaveChangesAsync(ct);
        return true;
    }
}
