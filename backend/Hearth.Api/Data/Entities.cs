namespace Hearth.Api.Data;

// Property names map to the frontend's snake_case fields (src/lib/types.ts) through the
// JSON naming policy, and to snake_case columns through HearthDb. Initial values match the
// defaults the app relied on in the old Supabase schema.

public interface IEntity
{
    Guid Id { get; set; }
}

public interface IHasCreatedAt
{
    DateTimeOffset CreatedAt { get; set; }
}

public class Profile : IEntity, IHasCreatedAt
{
    public Guid Id { get; set; }
    public int ProteinTargetG { get; set; } = 25;
    public int NoRepeatDays { get; set; } = 10;
    /// <summary>0 = Sunday … 6 = Saturday.</summary>
    public List<int> EggWeekdays { get; set; } = [];
    /// <summary>Nightly "settle your money" push (Push/NightlyReminderService).</summary>
    public bool MoneyReminderEnabled { get; set; } = true;
    public TimeOnly MoneyReminderTime { get; set; } = new(21, 30);
    /// <summary>The local date the reminder last went out, so a restart doesn't send it twice.</summary>
    public DateOnly? MoneyReminderSentOn { get; set; }
    public DateTimeOffset CreatedAt { get; set; }
}

public class Recipe : IEntity, IHasCreatedAt
{
    public Guid Id { get; set; }
    public string Name { get; set; } = "";
    public string Role { get; set; } = "main";
    public string Diet { get; set; } = "veg";
    public string Category { get; set; } = "curry";
    public int ProteinG { get; set; }
    public string Status { get; set; } = "regular";
    public string? SourceUrl { get; set; }
    public string? Notes { get; set; }
    public DateTimeOffset CreatedAt { get; set; }
}

public class DaySetting : IEntity
{
    public Guid Id { get; set; }
    public DateOnly Date { get; set; }
    public bool IsEggDay { get; set; }
}

public class MealPlan : IEntity
{
    public Guid Id { get; set; }
    public DateOnly Date { get; set; }
    public string Slot { get; set; } = "lunch";
    public Guid? MainRecipeId { get; set; }
    /// <summary>No foreign key: deleting a recipe removes its id here (see TableEndpoints).</summary>
    public List<Guid> SideRecipeIds { get; set; } = [];
}

public class Activity : IEntity, IHasCreatedAt
{
    public Guid Id { get; set; }
    public string Name { get; set; } = "";
    public string Kind { get; set; } = "checkbox";
    public int? TargetMinutes { get; set; }
    /// <summary>0 = Sunday … 6 = Saturday.</summary>
    public List<int> Weekdays { get; set; } = [0, 1, 2, 3, 4, 5, 6];
    public string Color { get; set; } = "#1f4d3a";
    public bool Active { get; set; } = true;
    public int SortOrder { get; set; }
    public DateTimeOffset CreatedAt { get; set; }
}

public class ActivityLog : IEntity
{
    public Guid Id { get; set; }
    public Guid ActivityId { get; set; }
    public DateOnly Date { get; set; }
    public bool Done { get; set; }
    public int Minutes { get; set; }
}

public class Note : IEntity, IHasCreatedAt
{
    public Guid Id { get; set; }
    public string Title { get; set; } = "";
    public string? Body { get; set; }
    public DateOnly? DueDate { get; set; }
    public TimeOnly? DueTime { get; set; }
    public bool Done { get; set; }
    public bool Pinned { get; set; }
    public DateTimeOffset CreatedAt { get; set; }
}

// ---- Money (docs/MONEY-PLAN.md). Amounts are whole paise (long), never floating point.
// Balances are signed from the user's side: bank/cash/wallet positive, card/loan negative (owed).

public class Account : IEntity, IHasCreatedAt
{
    public Guid Id { get; set; }
    public string Name { get; set; } = "";
    /// <summary>bank, cash, wallet, card or loan.</summary>
    public string Kind { get; set; } = "bank";
    public string? Institution { get; set; }
    public string? Last4 { get; set; }
    /// <summary>Signed balance on <see cref="OpeningDate"/>: negative for what's owed on a card or loan.</summary>
    public long OpeningBalancePaise { get; set; }
    public DateOnly OpeningDate { get; set; }
    public long? CreditLimitPaise { get; set; }
    public int? StatementDay { get; set; }
    public int? DueDay { get; set; }
    public bool Archived { get; set; }
    public int SortOrder { get; set; }
    public string? Notes { get; set; }
    public DateTimeOffset CreatedAt { get; set; }
}

public class Category : IEntity, IHasCreatedAt
{
    public Guid Id { get; set; }
    public string Name { get; set; } = "";
    /// <summary>expense or income.</summary>
    public string Kind { get; set; } = "expense";
    /// <summary>Set for a subcategory. Only one level of nesting.</summary>
    public Guid? ParentId { get; set; }
    /// <summary>Fixed name for a category the server relies on (e.g. "loan_interest"); null for the user's own.</summary>
    public string? Key { get; set; }
    public bool Archived { get; set; }
    public int SortOrder { get; set; }
    public DateTimeOffset CreatedAt { get; set; }
}

public class Holding : IEntity, IHasCreatedAt
{
    public Guid Id { get; set; }
    public string Name { get; set; } = "";
    /// <summary>mutual_fund, stock, fd, rd, ppf, epf, nps, gold, bond or other.</summary>
    public string Kind { get; set; } = "mutual_fund";
    public string? Institution { get; set; }
    /// <summary>Amount invested before tracking started; invest/redeem entries add to it.</summary>
    public long OpeningInvestedPaise { get; set; }
    public DateOnly? MaturityDate { get; set; }
    public bool Archived { get; set; }
    public string? Notes { get; set; }
    public DateTimeOffset CreatedAt { get; set; }
}

public class HoldingValue : IEntity
{
    public Guid Id { get; set; }
    public Guid HoldingId { get; set; }
    public DateOnly Date { get; set; }
    public long ValuePaise { get; set; }
}

/// <summary>A repeating (or one-off) bill, income, transfer or SIP. Due dates are computed, never stored.</summary>
public class Recurring : IEntity, IHasCreatedAt
{
    public Guid Id { get; set; }
    public string Name { get; set; } = "";
    /// <summary>expense, income, transfer or invest.</summary>
    public string Type { get; set; } = "expense";
    /// <summary>Null when the amount varies.</summary>
    public long? AmountPaise { get; set; }
    public Guid AccountId { get; set; }
    public Guid? ToAccountId { get; set; }
    public Guid? HoldingId { get; set; }
    public Guid? CategoryId { get; set; }
    public List<string> Tags { get; set; } = [];
    public DateOnly FirstDue { get; set; }
    /// <summary>Null for a one-off; otherwise 1, 2, 3, 6 or 12.</summary>
    public int? EveryMonths { get; set; }
    public DateOnly? EndsOn { get; set; }
    public int RemindDays { get; set; } = 3;
    public bool Autopay { get; set; }
    public bool Active { get; set; } = true;
    public string? Link { get; set; }
    public string? Notes { get; set; }
    public DateTimeOffset CreatedAt { get; set; }
}

/// <summary>One ledger entry. A settled occurrence of a recurring item is the entry with its (recurring_id, due_date).</summary>
public class Transaction : IEntity, IHasCreatedAt
{
    public Guid Id { get; set; }
    public DateOnly Date { get; set; }
    /// <summary>expense, income, transfer, invest, redeem or adjustment.</summary>
    public string Type { get; set; } = "expense";
    /// <summary>Positive, except an adjustment, which is signed.</summary>
    public long AmountPaise { get; set; }
    /// <summary>The account money leaves (expense, transfer, invest) or arrives in (income, redeem); an adjustment's account.</summary>
    public Guid AccountId { get; set; }
    public Guid? ToAccountId { get; set; }
    public Guid? HoldingId { get; set; }
    public Guid? CategoryId { get; set; }
    public List<string> Tags { get; set; } = [];
    public string? Payee { get; set; }
    public string? Note { get; set; }
    public Guid? RecurringId { get; set; }
    public DateOnly? DueDate { get; set; }
    /// <summary>confirmed, unconfirmed (auto-posted) or skipped (an occurrence that didn't happen; not money).</summary>
    public string Status { get; set; } = "confirmed";
    public DateTimeOffset CreatedAt { get; set; }
}

public class PushSubscription : IEntity, IHasCreatedAt
{
    public Guid Id { get; set; }
    public string Endpoint { get; set; } = "";
    public string P256dh { get; set; } = "";
    public string Auth { get; set; } = "";
    public DateTimeOffset? LastOkAt { get; set; }
    public DateTimeOffset CreatedAt { get; set; }
}
