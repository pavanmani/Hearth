using Hearth.Api.Data;
using Microsoft.EntityFrameworkCore;

namespace Hearth.Api.Money;

/// <summary>
/// Starter categories, inserted once at startup when there are none. The user edits them freely
/// afterwards. "Loan interest" carries a fixed key because reconciling a loan files interest there.
/// </summary>
public static class MoneySeeder
{
    private static readonly (string Name, string[] Subs)[] Spending =
    [
        ("Food", ["Groceries", "Eating out", "Food delivery"]),
        ("Transport", ["Fuel", "Cab/Auto", "Metro/Bus"]),
        ("Home", ["Rent", "Maintenance", "Electricity", "Water", "Gas"]),
        ("Bills", ["Phone", "Broadband", "OTT"]),
        ("Health", []),
        ("Shopping", []),
        ("Family", []),
        ("Travel", []),
        ("Education", []),
        ("Gifts", []),
        ("Fees", ["Loan interest", "Card fees", "Bank charges"]),
    ];

    private static readonly string[] Income = ["Salary", "Interest", "Dividends", "Refund", "Cashback", "Other income"];

    public static async Task SeedAsync(HearthDb db, TimeProvider time)
    {
        if (await db.Categories.AnyAsync()) return;
        var now = time.GetUtcNow();
        Category Make(string name, string kind, int order, Guid? parent = null) => new()
        {
            Id = Guid.CreateVersion7(), Name = name, Kind = kind, SortOrder = order, ParentId = parent, CreatedAt = now,
            Key = name == "Loan interest" ? "loan_interest" : null,
        };

        var order = 0;
        foreach (var (name, subs) in Spending)
        {
            var parent = Make(name, "expense", ++order);
            db.Categories.Add(parent);
            var subOrder = 0;
            foreach (var sub in subs) db.Categories.Add(Make(sub, "expense", ++subOrder, parent.Id));
        }
        foreach (var name in Income) db.Categories.Add(Make(name, "income", ++order));
        await db.SaveChangesAsync();
    }
}
