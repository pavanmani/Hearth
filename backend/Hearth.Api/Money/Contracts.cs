namespace Hearth.Api.Money;

// Request and response shapes of /api/money (snake_case on the wire through Api/Json.cs).
// Amounts are whole paise. Responses carry computed values (balances, statements, statuses),
// so any client (the web app now, a native app later) only displays them.

// ---- Requests

public sealed record AccountInput
{
    public string Name { get; init; } = "";
    public string Kind { get; init; } = "bank";
    public string? Institution { get; init; }
    public string? Last4 { get; init; }
    /// <summary>The balance on the opening date; for a card or loan, the amount owed (positive).</summary>
    public long OpeningAmountPaise { get; init; }
    /// <summary>Defaults to today.</summary>
    public DateOnly? OpeningDate { get; init; }
    public long? CreditLimitPaise { get; init; }
    public int? StatementDay { get; init; }
    public int? DueDay { get; init; }
    public bool Archived { get; init; }
    public int SortOrder { get; init; }
    public string? Notes { get; init; }
    /// <summary>Creating a card with a due day: also add its monthly bill, paid from this account (amount varies, defaults to the statement).</summary>
    public Guid? CreateBillFromAccountId { get; init; }
}

public sealed record ReconcileInput
{
    /// <summary>The real balance; for a card or loan, the amount owed (positive).</summary>
    public long ActualPaise { get; init; }
    public DateOnly? Date { get; init; }
}

public sealed record CategoryInput
{
    public string Name { get; init; } = "";
    /// <summary>expense or income; a subcategory takes its parent's kind when this is left out.</summary>
    public string? Kind { get; init; }
    public Guid? ParentId { get; init; }
    public bool Archived { get; init; }
    public int? SortOrder { get; init; }
}

public sealed record EntryInput
{
    /// <summary>Defaults to today.</summary>
    public DateOnly? Date { get; init; }
    public string Type { get; init; } = "expense";
    public long AmountPaise { get; init; }
    public Guid AccountId { get; init; }
    public Guid? ToAccountId { get; init; }
    public Guid? HoldingId { get; init; }
    public Guid? CategoryId { get; init; }
    public List<string>? Tags { get; init; }
    public string? Payee { get; init; }
    public string? Note { get; init; }
}

public sealed record RecurringInput
{
    public string Name { get; init; } = "";
    public string Type { get; init; } = "expense";
    /// <summary>Leave out when the amount varies.</summary>
    public long? AmountPaise { get; init; }
    public Guid AccountId { get; init; }
    public Guid? ToAccountId { get; init; }
    public Guid? HoldingId { get; init; }
    public Guid? CategoryId { get; init; }
    public List<string>? Tags { get; init; }
    public DateOnly FirstDue { get; init; }
    /// <summary>Leave out for a one-off; otherwise 1, 2, 3, 6 or 12.</summary>
    public int? EveryMonths { get; init; }
    public DateOnly? EndsOn { get; init; }
    public int RemindDays { get; init; } = 3;
    public bool Autopay { get; init; }
    public bool Active { get; init; } = true;
    public string? Link { get; init; }
    public string? Notes { get; init; }
}

public sealed record PayInput
{
    /// <summary>Defaults to the item's amount, or for a card bill the statement amount due.</summary>
    public long? AmountPaise { get; init; }
    /// <summary>The day it was paid; defaults to today.</summary>
    public DateOnly? Date { get; init; }
    /// <summary>Pay from another account this time.</summary>
    public Guid? AccountId { get; init; }
}

public sealed record HoldingInput
{
    public string Name { get; init; } = "";
    public string Kind { get; init; } = "mutual_fund";
    public string? Institution { get; init; }
    public long OpeningInvestedPaise { get; init; }
    public DateOnly? MaturityDate { get; init; }
    public bool Archived { get; init; }
    public string? Notes { get; init; }
}

public sealed record ValueInput
{
    /// <summary>Defaults to today.</summary>
    public DateOnly? Date { get; init; }
    public long ValuePaise { get; init; }
}

// ---- Responses

public sealed record AccountView(
    Guid Id,
    string Name,
    string Kind,
    string? Institution,
    string? Last4,
    long OpeningAmountPaise,
    DateOnly OpeningDate,
    long? CreditLimitPaise,
    int? StatementDay,
    int? DueDay,
    bool Archived,
    int SortOrder,
    string? Notes,
    /// <summary>Signed: negative is owed.</summary>
    long BalancePaise,
    /// <summary>Cards and loans: what you owe now (never negative).</summary>
    long? OwedPaise,
    CardStatement? Statement);

/// <summary>What DELETE did: removed it, or archived it because entries still use it.</summary>
public sealed record DeleteResult(bool Deleted, bool Archived);

public sealed record CategoryView(
    Guid Id,
    string Name,
    string Kind,
    Guid? ParentId,
    bool Archived,
    int SortOrder,
    int EntryCount,
    List<CategoryView> Children);

public sealed record EntryView(
    Guid Id,
    DateOnly Date,
    string Type,
    long AmountPaise,
    /// <summary>in, out or move (a transfer between your own accounts).</summary>
    string Flow,
    Guid AccountId,
    string AccountName,
    Guid? ToAccountId,
    string? ToAccountName,
    Guid? HoldingId,
    string? HoldingName,
    Guid? CategoryId,
    string? CategoryName,
    string? ParentCategoryName,
    List<string> Tags,
    string? Payee,
    string? Note,
    Guid? RecurringId,
    DateOnly? DueDate,
    string Status,
    DateTimeOffset CreatedAt);

public sealed record DayGroup(DateOnly Date, long SpendPaise, long IncomePaise, List<EntryView> Entries);

public sealed record EntryPage(List<DayGroup> Days, int? NextCursor, int Total, long SpendPaise, long IncomePaise);

public sealed record TagCount(string Tag, int Count);

public sealed record RecurringView(
    Guid Id,
    string Name,
    string Type,
    long? AmountPaise,
    Guid AccountId,
    string AccountName,
    Guid? ToAccountId,
    string? ToAccountName,
    Guid? HoldingId,
    string? HoldingName,
    Guid? CategoryId,
    string? CategoryName,
    List<string> Tags,
    DateOnly FirstDue,
    int? EveryMonths,
    DateOnly? EndsOn,
    int RemindDays,
    bool Autopay,
    bool Active,
    string? Link,
    string? Notes,
    /// <summary>The next occurrence still to deal with (overdue, due or upcoming), if any.</summary>
    DateOnly? NextDue,
    string? NextStatus);

public sealed record RecurringDetail(RecurringView Item, List<EntryView> History, string CalendarUrl);

public sealed record OccurrenceView(
    Guid RecurringId,
    string Name,
    string Type,
    DateOnly DueDate,
    /// <summary>paid, unconfirmed, skipped, overdue, due or upcoming.</summary>
    string Status,
    /// <summary>The entry's amount once settled; otherwise the expected amount (null when it varies).</summary>
    long? AmountPaise,
    /// <summary>For a card bill: the statement amount due.</summary>
    long? SuggestedAmountPaise,
    bool Varies,
    bool Autopay,
    Guid AccountId,
    string AccountName,
    string? ToAccountName,
    Guid? EntryId,
    DateOnly? PaidOn,
    string? Link);

public sealed record BillsView(
    string Month,
    MonthTotals Totals,
    List<OccurrenceView> Overdue,
    List<OccurrenceView> Unconfirmed,
    List<OccurrenceView> ThisWeek,
    List<OccurrenceView> LaterThisMonth,
    List<OccurrenceView> NextMonth,
    List<OccurrenceView> PaidRecently);

public sealed record HoldingView(
    Guid Id,
    string Name,
    string Kind,
    string? Institution,
    long OpeningInvestedPaise,
    DateOnly? MaturityDate,
    bool Archived,
    string? Notes,
    HoldingSummary Summary);

public sealed record HoldingValueView(DateOnly Date, long ValuePaise);

public sealed record HoldingDetail(HoldingView Holding, List<HoldingValueView> Values, List<EntryView> Entries, List<RecurringView> Sips);

public sealed record HoldingsView(long InvestedPaise, long ValuePaise, long GainPaise, List<HoldingView> Holdings);

public sealed record ReconcileResult(AccountView Account, EntryView? Adjustment);

public sealed record SpendReport(string Month, string By, Guid? ParentId, string? ParentName, long TotalPaise, List<SpendItem> Items);

public sealed record Overview(
    DateOnly Today,
    string Month,
    NetWorth NetWorth,
    List<AccountView> Accounts,
    long SpendPaise,
    long IncomePaise,
    List<SpendItem> ByCategory,
    List<MonthFlow> Trend,
    List<OccurrenceView> Attention,
    long InvestedPaise,
    long InvestmentGainPaise);
