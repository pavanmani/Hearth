using Hearth.Api.Data;

namespace Hearth.Api.Money;

/// <summary>
/// Autopay items (auto-debits, salary credits, SIPs, card subscriptions) are entered by the server
/// on their due date, at the expected amount, as "unconfirmed": balances stay right, and the user
/// confirms with one tap, so a failed debit can't hide.
/// </summary>
public static class Autopost
{
    /// <summary>Occurrences of autopay items due on or before today with no entry yet (from the day each item was added).</summary>
    public static List<Occurrence> DueForAutopost(
        IEnumerable<Recurring> items, IEnumerable<Transaction> entries, DateOnly today, Func<Recurring, DateOnly> startsOn) =>
        Schedule.Occurrences(items.Where(i => i.Autopay && i.Active), entries, DateOnly.MinValue, today, today, startsOn)
            .Where(o => o.Entry is null)
            .ToList();

    /// <summary>The entry for an occurrence, with the given amount (the item's, or a card's statement amount).</summary>
    public static Transaction EntryFor(Occurrence o, long amountPaise, string status, DateOnly? paidOn = null, Guid? accountId = null) => new()
    {
        Date = paidOn ?? o.DueDate,
        Type = o.Item.Type,
        AmountPaise = amountPaise,
        AccountId = accountId ?? o.Item.AccountId,
        ToAccountId = o.Item.ToAccountId,
        HoldingId = o.Item.HoldingId,
        CategoryId = o.Item.CategoryId,
        Tags = [.. o.Item.Tags],
        Payee = o.Item.Name,
        RecurringId = o.Item.Id,
        DueDate = o.DueDate,
        Status = status,
    };
}
