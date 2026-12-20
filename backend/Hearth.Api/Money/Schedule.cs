using Hearth.Api.Data;

namespace Hearth.Api.Money;

/// <summary>An occurrence's state: from its entry (paid, unconfirmed, skipped) or from the date (overdue, due, upcoming).</summary>
public static class OccurrenceStatus
{
    public const string Paid = "paid";
    public const string Unconfirmed = "unconfirmed";
    public const string Skipped = "skipped";
    public const string Overdue = "overdue";
    public const string Due = "due";
    public const string Upcoming = "upcoming";

    public static bool IsSettled(string status) => status is Paid or Unconfirmed or Skipped;
}

/// <summary>One due date of a recurring item, with the entry that settled it, if any.</summary>
public sealed record Occurrence(Recurring Item, DateOnly DueDate, string Status, Transaction? Entry);

public sealed record BillGroups(
    IReadOnlyList<Occurrence> Overdue,
    IReadOnlyList<Occurrence> Unconfirmed,
    IReadOnlyList<Occurrence> ThisWeek,
    IReadOnlyList<Occurrence> LaterThisMonth,
    IReadOnlyList<Occurrence> NextMonth,
    IReadOnlyList<Occurrence> PaidRecently);

/// <summary>A month's money going out to recurring items, and income expected from them.</summary>
public sealed record MonthTotals(
    long ToPayPaise,
    int VaryingUnpaid,
    long PaidPaise,
    long IncomeExpectedPaise,
    long IncomeReceivedPaise);

/// <summary>
/// Due dates of recurring items. They are computed, never stored: only what happened (an entry)
/// is stored, so editing an item moves its future dates and leaves history on the old ones.
/// </summary>
public static class Schedule
{
    /// <summary>
    /// The due dates of an item between from and to (inclusive). Each step is computed from
    /// first_due, so a bill due on the 31st falls on 28/29 February and returns to the 31st in March.
    /// </summary>
    public static IEnumerable<DateOnly> DueDates(Recurring item, DateOnly from, DateOnly to)
    {
        if (!item.Active) yield break;
        for (var i = 0; ; i++)
        {
            if (item.EveryMonths is null && i > 0) yield break;
            var date = item.FirstDue.AddMonths(i * (item.EveryMonths ?? 0));
            if (date > to || (item.EndsOn is { } end && date > end)) yield break;
            if (date >= from) yield return date;
        }
    }

    /// <summary>True if the date is one of the item's due dates (ignoring whether it is active).</summary>
    public static bool IsDueDate(Recurring item, DateOnly date) =>
        DueDates(new Recurring
        {
            FirstDue = item.FirstDue, EveryMonths = item.EveryMonths, EndsOn = item.EndsOn, Active = true,
        }, date, date).Any();

    /// <summary>
    /// Occurrences with due dates in [from, to]: every computed date counted from the item's
    /// start (the day it was added; earlier dates are ignored, never shown as overdue), plus any
    /// entry left on a date that is no longer a due date (after the due day changed), as history.
    /// </summary>
    public static List<Occurrence> Occurrences(
        IEnumerable<Recurring> items,
        IEnumerable<Transaction> entries,
        DateOnly from,
        DateOnly to,
        DateOnly today,
        Func<Recurring, DateOnly> startsOn)
    {
        var byItem = entries
            .Where(e => e.RecurringId is not null && e.DueDate is not null)
            .ToLookup(e => e.RecurringId!.Value);
        var result = new List<Occurrence>();
        foreach (var item in items)
        {
            var settled = byItem[item.Id].ToDictionary(e => e.DueDate!.Value);
            var start = startsOn(item);
            foreach (var date in DueDates(item, from, to))
            {
                if (settled.Remove(date, out var entry)) result.Add(new(item, date, StatusOf(entry), entry));
                else if (date >= start) result.Add(new(item, date, StatusFromDate(item, date, today), null));
            }
            foreach (var (date, entry) in settled)
                if (date >= from && date <= to) result.Add(new(item, date, StatusOf(entry), entry));
        }
        return result.OrderBy(o => o.DueDate).ThenBy(o => o.Item.Name).ToList();
    }

    private static string StatusOf(Transaction entry) => entry.Status switch
    {
        "unconfirmed" => OccurrenceStatus.Unconfirmed,
        "skipped" => OccurrenceStatus.Skipped,
        _ => OccurrenceStatus.Paid,
    };

    private static string StatusFromDate(Recurring item, DateOnly date, DateOnly today) =>
        date < today ? OccurrenceStatus.Overdue
        : date <= today.AddDays(item.RemindDays) ? OccurrenceStatus.Due
        : OccurrenceStatus.Upcoming;

    /// <summary>The Bills page sections. Open items are bucketed by date; settled ones from the last 30 days are history.</summary>
    public static BillGroups GroupForBills(IEnumerable<Occurrence> occurrences, DateOnly today)
    {
        var all = occurrences.ToList();
        var open = all.Where(o => !OccurrenceStatus.IsSettled(o.Status) && o.Status != OccurrenceStatus.Overdue).ToList();
        var weekEnd = today.AddDays(6);
        var monthEnd = new DateOnly(today.Year, today.Month, 1).AddMonths(1).AddDays(-1);
        var nextMonthEnd = monthEnd.AddDays(1).AddMonths(1).AddDays(-1);
        return new BillGroups(
            Overdue: all.Where(o => o.Status == OccurrenceStatus.Overdue).ToList(),
            Unconfirmed: all.Where(o => o.Status == OccurrenceStatus.Unconfirmed).ToList(),
            ThisWeek: open.Where(o => o.DueDate <= weekEnd).ToList(),
            LaterThisMonth: open.Where(o => o.DueDate > weekEnd && o.DueDate <= monthEnd).ToList(),
            NextMonth: open.Where(o => o.DueDate > weekEnd && o.DueDate > monthEnd && o.DueDate <= nextMonthEnd).ToList(),
            PaidRecently: all
                .Where(o => o.Status is OccurrenceStatus.Paid or OccurrenceStatus.Skipped)
                .Where(o => (o.Entry?.Date ?? o.DueDate) >= today.AddDays(-30) && (o.Entry?.Date ?? o.DueDate) <= today)
                .OrderByDescending(o => o.Entry?.Date ?? o.DueDate)
                .ToList());
    }

    /// <summary>
    /// Totals for the occurrences due in one month. Money going out (bills, card and loan payments,
    /// SIPs) and income are kept apart. Unknown ("varies") amounts are counted, not guessed.
    /// </summary>
    public static MonthTotals MonthTotalsFor(IEnumerable<Occurrence> monthOccurrences)
    {
        long toPay = 0, paid = 0, incomeExpected = 0, incomeReceived = 0;
        var varying = 0;
        foreach (var o in monthOccurrences)
        {
            if (o.Status == OccurrenceStatus.Skipped) continue;
            var income = o.Item.Type == "income";
            if (o.Entry is { } entry)
            {
                if (income) incomeReceived += entry.AmountPaise;
                else paid += entry.AmountPaise;
            }
            else if (income) incomeExpected += o.Item.AmountPaise ?? 0;
            else if (o.Item.AmountPaise is { } amount) toPay += amount;
            else varying++;
        }
        return new MonthTotals(toPay, varying, paid, incomeExpected, incomeReceived);
    }
}
