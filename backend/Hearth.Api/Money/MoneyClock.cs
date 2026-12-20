namespace Hearth.Api.Money;

/// <summary>
/// "Today" and "now" in the user's time zone (Reminders:TimeZone, default Asia/Kolkata), so due
/// dates, autopost and the nightly reminder don't drift with the server's UTC clock.
/// TimeProvider is injected so tests can move time.
/// </summary>
public sealed class MoneyClock(TimeProvider time, IConfiguration config)
{
    public TimeZoneInfo Zone { get; } = TimeZoneInfo.FindSystemTimeZoneById(config["Reminders:TimeZone"] ?? "Asia/Kolkata");

    public DateTimeOffset Now => TimeZoneInfo.ConvertTime(time.GetUtcNow(), Zone);

    public DateOnly Today => DateOnly.FromDateTime(Now.DateTime);

    public DateTimeOffset UtcNow => time.GetUtcNow();

    /// <summary>The local calendar date of an instant (e.g. a row's created_at).</summary>
    public DateOnly DateOf(DateTimeOffset instant) => DateOnly.FromDateTime(TimeZoneInfo.ConvertTime(instant, Zone).DateTime);
}
