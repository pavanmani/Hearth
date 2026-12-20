using Hearth.Api.Api;
using Hearth.Api.Data;

namespace Hearth.Api.Money;

/// <summary>
/// Money rules that a database CHECK can't express, with messages fit to show the user.
/// Pure: the caller loads the rows an entity refers to and passes them in. Each failure throws
/// <see cref="BadRowException"/>, which the API turns into a 400.
/// </summary>
public static class Validation
{
    public static readonly string[] EntryTypes = ["expense", "income", "transfer", "invest", "redeem", "adjustment"];
    public static readonly string[] RecurringTypes = ["expense", "income", "transfer", "invest"];
    public static readonly string[] HoldingKinds = ["mutual_fund", "stock", "fd", "rd", "ppf", "epf", "nps", "gold", "bond", "other"];
    public static readonly int[] Intervals = [1, 2, 3, 6, 12];
    public const int MaxTags = 10;

    private static void Require(bool ok, string message)
    {
        if (!ok) throw new BadRowException(message);
    }

    /// <summary>Trimmed, without a leading '#', lower case, no blanks or repeats.</summary>
    public static List<string> NormalizeTags(IEnumerable<string>? tags)
    {
        var result = (tags ?? [])
            .Select(t => t.Trim().TrimStart('#').Trim().ToLowerInvariant())
            .Where(t => t.Length > 0)
            .Distinct()
            .ToList();
        Require(result.Count <= MaxTags, $"Use at most {MaxTags} tags.");
        Require(result.All(t => t.Length <= 30), "Keep each tag to 30 characters.");
        return result;
    }

    public static string Name(string? name, string what = "a name")
    {
        var trimmed = name?.Trim() ?? "";
        Require(trimmed.Length > 0, $"Give {what}.");
        Require(trimmed.Length <= 80, "Keep the name to 80 characters.");
        return trimmed;
    }

    public static string? Optional(string? text, int max = 500)
    {
        var trimmed = text?.Trim();
        if (string.IsNullOrEmpty(trimmed)) return null;
        Require(trimmed.Length <= max, $"Keep it to {max} characters.");
        return trimmed;
    }

    public static void Account(Account a)
    {
        a.Name = Name(a.Name);
        a.Institution = Optional(a.Institution, 80);
        a.Last4 = Optional(a.Last4, 20);
        a.Notes = Optional(a.Notes);
        Require(AccountKinds.All.Contains(a.Kind), "Unknown account kind.");
        Require(a.Last4 is null || (a.Last4.Length == 4 && a.Last4.All(char.IsAsciiDigit)),
            "Last 4 digits only: never store a full account or card number.");
        if (a.Kind != "card")
            Require(a.CreditLimitPaise is null && a.StatementDay is null && a.DueDay is null,
                "Credit limit, statement day and due day are for cards only.");
        Require(a.CreditLimitPaise is null or >= 0, "The credit limit can't be negative.");
        Require((a.StatementDay is null or (>= 1 and <= 31)) && (a.DueDay is null or (>= 1 and <= 31)), "Days of the month run from 1 to 31.");
    }

    public static void Category(Category c, Category? parent, bool hasChildren)
    {
        c.Name = Name(c.Name);
        Require(c.Kind is "expense" or "income", "A category is for spending or for income.");
        if (c.ParentId is null) return;
        Require(parent is not null, "That parent category doesn't exist.");
        Require(parent!.Id != c.Id, "A category can't be its own parent.");
        Require(parent.ParentId is null, "Subcategories go one level deep: pick a top-level category as the parent.");
        Require(parent.Kind == c.Kind, "A subcategory must be the same kind (spending or income) as its parent.");
        Require(!hasChildren, "This category has subcategories, so it can't become one itself.");
    }

    public static void Holding(Holding h)
    {
        h.Name = Name(h.Name);
        h.Institution = Optional(h.Institution, 80);
        h.Notes = Optional(h.Notes);
        Require(HoldingKinds.Contains(h.Kind), "Unknown investment kind.");
        Require(h.OpeningInvestedPaise >= 0, "The amount invested can't be negative.");
    }

    /// <summary>What an entry or recurring item of a given type must point at.</summary>
    private static void Shape(string type, Account? account, Account? to, Holding? holding, Category? category, bool newMoney)
    {
        Require(account is not null, "Choose an account.");
        if (newMoney) Require(!account!.Archived, $"'{account.Name}' is archived. Unarchive it to add entries.");
        switch (type)
        {
            case "expense" or "income":
                Require(to is null && holding is null, "Only transfers have a 'to' account, and only investments a holding.");
                Require(category is null || category.Kind == type,
                    type == "expense" ? "Pick a spending category." : "Pick an income category.");
                break;
            case "transfer":
                Require(to is not null, "Choose the account the money goes to.");
                Require(to!.Id != account!.Id, "A transfer needs two different accounts.");
                if (newMoney) Require(!to.Archived, $"'{to.Name}' is archived. Unarchive it to add entries.");
                Require(holding is null && category is null, "A transfer moves your own money, so it has no category.");
                break;
            case "invest" or "redeem":
                Require(holding is not null, "Choose the investment.");
                Require(to is null && category is null, "An investment entry has no category or 'to' account.");
                break;
            case "adjustment":
                Require(to is null && holding is null, "An adjustment belongs to one account.");
                Require(category is null || category.Kind == "expense", "Pick a spending category.");
                break;
        }
        Require(category is null || !category.Archived || !newMoney, $"'{category?.Name}' is archived.");
    }

    /// <param name="newMoney">True when creating the entry or moving it to another account (archived accounts are refused).</param>
    public static void Entry(Transaction e, Account? account, Account? to, Holding? holding, Category? category, bool newMoney)
    {
        Require(EntryTypes.Contains(e.Type), "Unknown entry type.");
        Require(e.Status is "confirmed" or "unconfirmed" or "skipped", "Unknown status.");
        if (e.Type == "adjustment") Require(e.AmountPaise != 0, "An adjustment needs an amount.");
        else if (e.Status != "skipped") Require(e.AmountPaise > 0, "Enter an amount above zero.");
        Shape(e.Type, account, to, holding, category, newMoney);
        e.Tags = NormalizeTags(e.Tags);
        e.Payee = Optional(e.Payee, 120);
        e.Note = Optional(e.Note);
    }

    public static void Recurring(Recurring r, Account? account, Account? to, Holding? holding, Category? category)
    {
        r.Name = Name(r.Name);
        Require(RecurringTypes.Contains(r.Type), "Unknown type: use expense, income, transfer or invest.");
        Require(r.AmountPaise is null or > 0, "Enter an amount above zero, or leave it empty if it varies.");
        Require(r.EveryMonths is null || Intervals.Contains(r.EveryMonths.Value), "Repeat every 1, 2, 3, 6 or 12 months.");
        Require(r.EndsOn is null || r.EndsOn >= r.FirstDue, "The end date is before the first due date.");
        Require(r.RemindDays is >= 0 and <= 30, "Remind between 0 and 30 days before.");
        r.Link = Optional(r.Link);
        Require(r.Link is null || Uri.TryCreate(r.Link, UriKind.Absolute, out var uri) && uri.Scheme is "https" or "http",
            "The link must be a web address (https://…).");
        Shape(r.Type, account, to, holding, category, newMoney: true);
        r.Tags = NormalizeTags(r.Tags);
        r.Notes = Optional(r.Notes);
    }
}
