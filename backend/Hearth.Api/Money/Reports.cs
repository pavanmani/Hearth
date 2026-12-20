using Hearth.Api.Data;

namespace Hearth.Api.Money;

/// <summary>One bar of a breakdown. Id is the category id (null for "Uncategorised"); for tags, Key is the tag.</summary>
public sealed record SpendItem(string Key, Guid? Id, string Name, long AmountPaise, int Count, bool HasChildren);

public sealed record MonthFlow(string Month, long SpendPaise, long IncomePaise);

/// <summary>
/// What counts as spending: expense entries, plus adjustments that carry a category (loan interest
/// found by reconciling). Transfers (card or loan payments), investments and plain balance
/// corrections move money between your own places, so they never count.
/// </summary>
public static class Reports
{
    public const string Uncategorised = "Uncategorised";
    public const string Untagged = "No tag";

    /// <summary>The amount an entry adds to spending (0 if it isn't spending).</summary>
    public static long SpendOf(Transaction e) => e.Status == "skipped" ? 0 : e.Type switch
    {
        "expense" => e.AmountPaise,
        "adjustment" when e.CategoryId is not null => -e.AmountPaise,
        _ => 0,
    };

    public static long IncomeOf(Transaction e) => e.Status != "skipped" && e.Type == "income" ? e.AmountPaise : 0;

    private static IEnumerable<Transaction> Spending(IEnumerable<Transaction> entries, DateOnly from, DateOnly to) =>
        entries.Where(e => e.Date >= from && e.Date <= to && SpendOf(e) != 0);

    /// <summary>
    /// Spending by category. Without a parent: subcategories roll up into their top-level category.
    /// With a parent: that category's subcategories, plus the entries filed on the parent itself.
    /// </summary>
    public static List<SpendItem> ByCategory(
        IEnumerable<Transaction> entries, IEnumerable<Category> categories, DateOnly from, DateOnly to, Guid? parentId = null)
    {
        var cats = categories.ToDictionary(c => c.Id);
        var hasChildren = cats.Values.Where(c => c.ParentId is not null).Select(c => c.ParentId!.Value).ToHashSet();
        Guid? TopOf(Guid? id) => id is { } x && cats.TryGetValue(x, out var c) ? c.ParentId ?? c.Id : null;

        var rows = Spending(entries, from, to);
        IEnumerable<(Guid? Id, Transaction E)> keyed = parentId is { } parent
            ? rows.Where(e => TopOf(e.CategoryId) == parent).Select(e => (e.CategoryId, e))
            : rows.Select(e => (TopOf(e.CategoryId), e));

        return keyed
            .GroupBy(x => x.Id)
            .Select(g =>
            {
                var name = g.Key is { } id && cats.TryGetValue(id, out var c)
                    ? (parentId is not null && id == parentId ? $"{c.Name} (general)" : c.Name)
                    : Uncategorised;
                return new SpendItem(
                    g.Key?.ToString() ?? "none", g.Key, name, g.Sum(x => SpendOf(x.E)), g.Count(),
                    parentId is null && g.Key is { } k && hasChildren.Contains(k));
            })
            .OrderByDescending(i => i.AmountPaise)
            .ThenBy(i => i.Name)
            .ToList();
    }

    /// <summary>Spending by tag. An entry with several tags counts under each, so the bars can add up to more than the total.</summary>
    public static List<SpendItem> ByTag(IEnumerable<Transaction> entries, DateOnly from, DateOnly to) =>
        Spending(entries, from, to)
            .SelectMany(e => e.Tags.Count == 0 ? [(Tag: Untagged, E: e)] : e.Tags.Select(t => (Tag: t, E: e)))
            .GroupBy(x => x.Tag)
            .Select(g => new SpendItem(g.Key, null, g.Key == Untagged ? Untagged : $"#{g.Key}", g.Sum(x => SpendOf(x.E)), g.Count(), false))
            .OrderByDescending(i => i.AmountPaise)
            .ThenBy(i => i.Name)
            .ToList();

    /// <summary>Spending and income for the given number of months, oldest first, ending with the month of endMonth.</summary>
    public static List<MonthFlow> Trend(IEnumerable<Transaction> entries, DateOnly endMonth, int months)
    {
        var list = entries.ToList();
        var first = new DateOnly(endMonth.Year, endMonth.Month, 1).AddMonths(-(months - 1));
        return Enumerable.Range(0, months).Select(i =>
        {
            var start = first.AddMonths(i);
            var end = start.AddMonths(1).AddDays(-1);
            var inMonth = list.Where(e => e.Date >= start && e.Date <= end).ToList();
            return new MonthFlow(start.ToString("yyyy-MM"), inMonth.Sum(SpendOf), inMonth.Sum(IncomeOf));
        }).ToList();
    }

    public static long TotalSpend(IEnumerable<Transaction> entries, DateOnly from, DateOnly to) =>
        entries.Where(e => e.Date >= from && e.Date <= to).Sum(SpendOf);

    public static long TotalIncome(IEnumerable<Transaction> entries, DateOnly from, DateOnly to) =>
        entries.Where(e => e.Date >= from && e.Date <= to).Sum(IncomeOf);
}
