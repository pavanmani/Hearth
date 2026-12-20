using Hearth.Api.Data;

namespace Hearth.Api.Money;

public static class AccountKinds
{
    public static readonly string[] All = ["bank", "cash", "wallet", "card", "loan"];

    /// <summary>Cards and loans hold what you owe: their balances are negative.</summary>
    public static bool IsLiability(string kind) => kind is "card" or "loan";
}

/// <summary>A card's last statement: what was owed when it closed, less what has been paid since.</summary>
public sealed record CardStatement(
    DateOnly StatementDate,
    DateOnly? DueDate,
    long StatementPaise,
    long PaidSincePaise,
    long AmountDuePaise,
    /// <summary>True when the card was added after the statement closed, so the amount due is today's balance.</summary>
    bool Estimated,
    long OwedPaise,
    long? AvailablePaise,
    /// <summary>Owed as a share of the limit, 0–1 (can exceed 1); null without a limit.</summary>
    double? Utilisation);

public sealed record HoldingSummary(
    long InvestedPaise,
    long ValuePaise,
    /// <summary>True when the value includes invest/redeem entries after the last value update (or there is none).</summary>
    bool Estimated,
    DateOnly? ValueDate,
    long GainPaise,
    double? GainRatio);

public sealed record NetWorth(long TotalPaise, long BankCashPaise, long InvestmentsPaise, long CardsPaise, long LoansPaise);

/// <summary>
/// Balances from the ledger. Every account uses one signed formula: money in is positive,
/// money out negative, so a card or loan's balance is minus what you owe. Rows dated before an
/// account's opening date are taken to be inside its opening balance; skipped rows aren't money.
/// </summary>
public static class Ledger
{
    /// <summary>The signed effect of an entry on one account.</summary>
    public static long EffectOn(Transaction e, Guid accountId)
    {
        if (e.Status == "skipped") return 0;
        long effect = 0;
        if (e.AccountId == accountId)
            effect += e.Type switch
            {
                "income" or "redeem" or "adjustment" => e.AmountPaise,
                _ => -e.AmountPaise, // expense, transfer (out), invest
            };
        if (e.Type == "transfer" && e.ToAccountId == accountId) effect += e.AmountPaise;
        return effect;
    }

    /// <summary>The balance at the end of a day (inclusive); null date means all entries.</summary>
    public static long Balance(Account account, IEnumerable<Transaction> entries, DateOnly? asOf = null)
    {
        var balance = account.OpeningBalancePaise;
        foreach (var e in entries)
        {
            if (e.Date < account.OpeningDate || (asOf is { } d && e.Date > d)) continue;
            balance += EffectOn(e, account.Id);
        }
        return balance;
    }

    public static Dictionary<Guid, long> Balances(IEnumerable<Account> accounts, IEnumerable<Transaction> entries)
    {
        var list = entries.ToList();
        return accounts.ToDictionary(a => a.Id, a => Balance(a, list));
    }

    /// <summary>The last date on or before today that falls on the given day of the month (clamped to month length).</summary>
    public static DateOnly LastDayOnOrBefore(int day, DateOnly today)
    {
        var thisMonth = Clamp(today.Year, today.Month, day);
        if (thisMonth <= today) return thisMonth;
        var prev = today.AddMonths(-1);
        return Clamp(prev.Year, prev.Month, day);
    }

    /// <summary>The first date after the given one that falls on the given day of the month.</summary>
    public static DateOnly NextDayAfter(int day, DateOnly after)
    {
        var thisMonth = Clamp(after.Year, after.Month, day);
        if (thisMonth > after) return thisMonth;
        var next = after.AddMonths(1);
        return Clamp(next.Year, next.Month, day);
    }

    public static DateOnly Clamp(int year, int month, int day) => new(year, month, Math.Min(day, DateTime.DaysInMonth(year, month)));

    /// <summary>
    /// The card's last statement (entries up to and including the statement day) and what is
    /// still due from it. Null when the card has no statement day.
    /// </summary>
    public static CardStatement? Statement(Account card, IEnumerable<Transaction> entries, DateOnly today)
    {
        var list = entries.ToList();
        var owed = Math.Max(0, -Balance(card, list));
        long? available = card.CreditLimitPaise is { } limit ? limit - owed : null;
        double? utilisation = card.CreditLimitPaise is > 0 ? (double)owed / card.CreditLimitPaise.Value : null;
        if (card.StatementDay is not { } statementDay) return null;

        var statementDate = LastDayOnOrBefore(statementDay, today);
        DateOnly? dueDate = card.DueDay is { } dueDay ? NextDayAfter(dueDay, statementDate) : null;
        if (card.OpeningDate > statementDate)
            return new CardStatement(statementDate, dueDate, owed, 0, owed, true, owed, available, utilisation);

        var atClose = Math.Max(0, -Balance(card, list, statementDate));
        var paidSince = list
            .Where(e => e.Date > statementDate && e.Date >= card.OpeningDate)
            .Select(e => EffectOn(e, card.Id))
            .Where(x => x > 0)
            .Sum();
        var due = Math.Max(0, atClose - paidSince);
        return new CardStatement(statementDate, dueDate, atClose, paidSince, due, false, owed, available, utilisation);
    }

    /// <summary>Invested = opening + invests − redeems; value = last value update plus invests/redeems after it.</summary>
    public static HoldingSummary Summary(Holding holding, IEnumerable<HoldingValue> values, IEnumerable<Transaction> entries)
    {
        var flows = entries
            .Where(e => e.HoldingId == holding.Id && e.Status != "skipped" && (e.Type == "invest" || e.Type == "redeem"))
            .ToList();
        static long Net(IEnumerable<Transaction> xs) => xs.Sum(e => e.Type == "invest" ? e.AmountPaise : -e.AmountPaise);

        var invested = holding.OpeningInvestedPaise + Net(flows);
        var latest = values.Where(v => v.HoldingId == holding.Id).MaxBy(v => v.Date);
        long value;
        bool estimated;
        if (latest is null)
        {
            value = invested;
            estimated = true;
        }
        else
        {
            var after = flows.Where(e => e.Date > latest.Date).ToList();
            value = Math.Max(0, latest.ValuePaise + Net(after));
            estimated = after.Count > 0;
        }
        var gain = value - invested;
        return new HoldingSummary(invested, value, estimated, latest?.Date, gain, invested > 0 ? (double)gain / invested : null);
    }

    public static NetWorth NetWorthOf(
        IEnumerable<Account> accounts, IReadOnlyDictionary<Guid, long> balances, IEnumerable<HoldingSummary> holdings)
    {
        long bankCash = 0, cards = 0, loans = 0;
        foreach (var a in accounts)
        {
            var b = balances.GetValueOrDefault(a.Id);
            switch (a.Kind)
            {
                case "card": cards += b; break;
                case "loan": loans += b; break;
                default: bankCash += b; break;
            }
        }
        var investments = holdings.Sum(h => h.ValuePaise);
        return new NetWorth(bankCash + investments + cards + loans, bankCash, investments, cards, loans);
    }

    /// <summary>
    /// The adjustment that brings an account to the actual balance (signed, as the ledger keeps it),
    /// or null if it already matches. On a loan, owing more than the ledger says is interest, so it
    /// gets the loan-interest category and counts as spending; other adjustments have no category.
    /// </summary>
    public static Transaction? ReconcileAdjustment(
        Account account, long currentBalance, long actualBalance, DateOnly date, Guid? loanInterestCategoryId)
    {
        var diff = actualBalance - currentBalance;
        if (diff == 0) return null;
        return new Transaction
        {
            Date = date,
            Type = "adjustment",
            AmountPaise = diff,
            AccountId = account.Id,
            CategoryId = account.Kind == "loan" && diff < 0 ? loanInterestCategoryId : null,
            Note = account.Kind == "loan" && diff < 0 ? "Interest (reconciled)" : "Balance reconciled",
        };
    }
}
