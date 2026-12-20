using System.Text;
using Hearth.Api.Data;

namespace Hearth.Api.Money;

/// <summary>
/// Indian-style rupee text for server-made messages (push, calendar): ₹1,23,456 or ₹1,234.50.
/// Written by hand so it doesn't depend on ICU culture data being in the container.
/// </summary>
public static class Rupees
{
    public static string Format(long paise)
    {
        var negative = paise < 0;
        var abs = (ulong)Math.Abs((decimal)paise);
        var rupees = abs / 100;
        var rest = abs % 100;
        var digits = rupees.ToString();
        var sb = new StringBuilder();
        if (digits.Length > 3)
        {
            var head = digits[..^3];
            for (var i = 0; i < head.Length; i++)
            {
                if (i > 0 && (head.Length - i) % 2 == 0) sb.Append(',');
                sb.Append(head[i]);
            }
            sb.Append(',');
            sb.Append(digits[^3..]);
        }
        else sb.Append(digits);
        if (rest != 0) sb.Append('.').Append(rest.ToString("00"));
        return (negative ? "−₹" : "₹") + sb;
    }
}

/// <summary>A pre-filled Google Calendar "create event" link that repeats like the item. No Google API access needed.</summary>
public static class CalendarLink
{
    public static string For(Recurring item)
    {
        var start = item.FirstDue;
        var dates = $"{start:yyyyMMdd}/{start.AddDays(1):yyyyMMdd}";
        var details = new List<string>();
        details.Add(item.AmountPaise is { } a ? Rupees.Format(a) : "Amount varies");
        if (item.Notes is { Length: > 0 } notes) details.Add(notes);
        if (item.Link is { Length: > 0 } link) details.Add(link);

        var query = new List<(string, string)>
        {
            ("action", "TEMPLATE"),
            ("text", item.Name),
            ("dates", dates),
            ("details", string.Join("\n", details)),
        };
        if (Rule(item) is { } rule) query.Add(("recur", rule));
        return "https://calendar.google.com/calendar/render?" +
               string.Join("&", query.Select(q => $"{q.Item1}={Uri.EscapeDataString(q.Item2)}"));
    }

    /// <summary>
    /// The RRULE. Days past the 28th need care: a plain BYMONTHDAY=31 would skip short months,
    /// while Hearth moves the date to the month's last day. -1 is the last day; "30,-1 with
    /// BYSETPOS=1" is the 30th, or the last day when the month is shorter.
    /// </summary>
    public static string? Rule(Recurring item)
    {
        if (item.EveryMonths is not { } every) return null;
        var parts = new List<string>();
        if (every == 12) parts.Add("FREQ=YEARLY");
        else
        {
            parts.Add("FREQ=MONTHLY");
            if (every > 1) parts.Add($"INTERVAL={every}");
            var day = item.FirstDue.Day;
            if (day == 31) parts.Add("BYMONTHDAY=-1");
            else if (day > 28) parts.Add($"BYMONTHDAY={day},-1;BYSETPOS=1");
        }
        if (item.EndsOn is { } end) parts.Add($"UNTIL={end:yyyyMMdd}");
        return "RRULE:" + string.Join(";", parts);
    }
}
