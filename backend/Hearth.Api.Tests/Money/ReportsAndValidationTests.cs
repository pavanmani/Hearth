using Hearth.Api.Api;
using Hearth.Api.Data;
using Hearth.Api.Money;

namespace Hearth.Api.Tests.Money;

public class ReportsTests
{
    private static DateOnly D(string s) => DateOnly.Parse(s);

    private static readonly Category Food = new() { Id = Guid.NewGuid(), Name = "Food", Kind = "expense" };
    private static readonly Category Groceries = new() { Id = Guid.NewGuid(), Name = "Groceries", Kind = "expense", ParentId = Food.Id };
    private static readonly Category EatingOut = new() { Id = Guid.NewGuid(), Name = "Eating out", Kind = "expense", ParentId = Food.Id };
    private static readonly Category Fees = new() { Id = Guid.NewGuid(), Name = "Fees", Kind = "expense" };
    private static readonly Category[] Cats = [Food, Groceries, EatingOut, Fees];

    private static Transaction Tx(string type, long amount, string date, Category? cat = null, string[]? tags = null, string status = "confirmed") => new()
    {
        Type = type, AmountPaise = amount, Date = D(date), CategoryId = cat?.Id, Tags = [.. tags ?? []], Status = status,
    };

    private static readonly Transaction[] Entries =
    [
        Tx("expense", 2_000_00, "2027-03-02", Groceries, ["home"]),
        Tx("expense", 800_00, "2027-03-03", EatingOut, ["office", "friday"]),
        Tx("expense", 200_00, "2027-03-04", Food),
        Tx("expense", 150_00, "2027-03-05"),
        Tx("adjustment", -3_000_00, "2027-03-06", Fees),     // loan interest found by reconciling: spending
        Tx("adjustment", 500_00, "2027-03-06"),              // a plain balance correction: not spending
        Tx("transfer", 9_000_00, "2027-03-07"),              // card payment: not spending
        Tx("invest", 5_000_00, "2027-03-08"),                // SIP: not spending
        Tx("expense", 700_00, "2027-03-09", Groceries, status: "skipped"),
        Tx("income", 90_000_00, "2027-03-31"),
        Tx("expense", 1_000_00, "2027-02-10", Groceries),
    ];

    [Fact]
    public void By_category_rolls_up_subcategories_and_ignores_non_spending()
    {
        var items = Reports.ByCategory(Entries, Cats, D("2027-03-01"), D("2027-03-31"));

        Assert.Equal([("Fees", 3_000_00L), ("Food", 3_000_00L), (Reports.Uncategorised, 150_00L)], items.Select(i => (i.Name, i.AmountPaise)));
        Assert.True(items.Single(i => i.Name == "Food").HasChildren);
        Assert.Equal(6_150_00, Reports.TotalSpend(Entries, D("2027-03-01"), D("2027-03-31")));
    }

    [Fact]
    public void Drilling_into_a_parent_lists_its_subcategories_and_general_entries()
    {
        var items = Reports.ByCategory(Entries, Cats, D("2027-03-01"), D("2027-03-31"), Food.Id);
        Assert.Equal([("Groceries", 2_000_00L), ("Eating out", 800_00L), ("Food (general)", 200_00L)], items.Select(i => (i.Name, i.AmountPaise)));
    }

    [Fact]
    public void By_tag_counts_an_entry_under_each_of_its_tags()
    {
        var items = Reports.ByTag(Entries, D("2027-03-01"), D("2027-03-31"));
        Assert.Equal(800_00, items.Single(i => i.Key == "office").AmountPaise);
        Assert.Equal(800_00, items.Single(i => i.Key == "friday").AmountPaise);
        Assert.Equal(2_000_00, items.Single(i => i.Key == "home").AmountPaise);
        Assert.Equal(3_350_00, items.Single(i => i.Key == Reports.Untagged).AmountPaise);
    }

    [Fact]
    public void Trend_lists_months_oldest_first()
    {
        var trend = Reports.Trend(Entries, D("2027-03-15"), 3);
        Assert.Equal([new MonthFlow("2027-01", 0, 0), new MonthFlow("2027-02", 1_000_00, 0), new MonthFlow("2027-03", 6_150_00, 90_000_00)], trend);
    }
}

public class ValidationTests
{
    private static Account Bank(bool archived = false) => new() { Id = Guid.NewGuid(), Name = "HDFC", Kind = "bank", Archived = archived };
    private static readonly Category Spend = new() { Id = Guid.NewGuid(), Name = "Food", Kind = "expense" };
    private static readonly Category Earn = new() { Id = Guid.NewGuid(), Name = "Salary", Kind = "income" };

    private static Transaction Tx(string type, long amount = 100) => new() { Type = type, AmountPaise = amount };

    [Fact]
    public void Tags_are_trimmed_lower_cased_without_hash_and_deduplicated()
    {
        Assert.Equal(["goa-trip", "office"], Validation.NormalizeTags([" #Goa-Trip ", "office", "OFFICE", " ", "#"]));
        Assert.Throws<BadRowException>(() => Validation.NormalizeTags(Enumerable.Range(0, 11).Select(i => $"t{i}")));
    }

    [Fact]
    public void Entry_rules()
    {
        var bank = Bank();
        Validation.Entry(Tx("expense"), bank, null, null, Spend, newMoney: true);
        Validation.Entry(Tx("income"), bank, null, null, Earn, newMoney: true);

        Assert.Throws<BadRowException>(() => Validation.Entry(Tx("expense"), bank, null, null, Earn, true));       // wrong category kind
        Assert.Throws<BadRowException>(() => Validation.Entry(Tx("expense", 0), bank, null, null, null, true));    // zero amount
        Assert.Throws<BadRowException>(() => Validation.Entry(Tx("expense"), null, null, null, null, true));       // no account
        Assert.Throws<BadRowException>(() => Validation.Entry(Tx("transfer"), bank, null, null, null, true));      // no destination
        Assert.Throws<BadRowException>(() => Validation.Entry(Tx("transfer"), bank, bank, null, null, true));      // to itself
        Assert.Throws<BadRowException>(() => Validation.Entry(Tx("transfer"), bank, Bank(), null, Spend, true));   // category on a transfer
        Assert.Throws<BadRowException>(() => Validation.Entry(Tx("invest"), bank, null, null, null, true));        // no holding
        Assert.Throws<BadRowException>(() => Validation.Entry(Tx("expense"), Bank(archived: true), null, null, null, true));
        Validation.Entry(Tx("expense"), Bank(archived: true), null, null, null, newMoney: false);                  // editing old history is fine
    }

    [Fact]
    public void Category_rules()
    {
        var food = new Category { Id = Guid.NewGuid(), Name = "Food", Kind = "expense" };
        var groceries = new Category { Id = Guid.NewGuid(), Name = "Groceries", Kind = "expense", ParentId = food.Id };

        Validation.Category(new Category { Name = "Veg", Kind = "expense", ParentId = food.Id }, food, false);
        Assert.Throws<BadRowException>(() => Validation.Category(new Category { Name = "X", Kind = "expense", ParentId = groceries.Id }, groceries, false));
        Assert.Throws<BadRowException>(() => Validation.Category(new Category { Name = "X", Kind = "income", ParentId = food.Id }, food, false));
        Assert.Throws<BadRowException>(() => Validation.Category(new Category { Name = "X", Kind = "expense", ParentId = food.Id }, food, hasChildren: true));
        Assert.Throws<BadRowException>(() => Validation.Category(new Category { Name = " ", Kind = "expense" }, null, false));
    }

    [Fact]
    public void Account_and_recurring_rules()
    {
        Assert.Throws<BadRowException>(() => Validation.Account(new Account { Name = "HDFC", Kind = "bank", Last4 = "1234567812345678" }));
        Assert.Throws<BadRowException>(() => Validation.Account(new Account { Name = "HDFC", Kind = "bank", StatementDay = 5 }));
        Assert.Throws<BadRowException>(() => Validation.Account(new Account { Name = "Card", Kind = "card", DueDay = 32 }));
        Validation.Account(new Account { Name = "Card", Kind = "card", Last4 = "4242", StatementDay = 5, DueDay = 25 });

        var bank = Bank();
        var ok = new Recurring { Name = "Rent", Type = "expense", AmountPaise = 100, EveryMonths = 1, FirstDue = DateOnly.Parse("2027-01-01") };
        Validation.Recurring(ok, bank, null, null, null);
        Assert.Throws<BadRowException>(() => Validation.Recurring(new Recurring { Name = "x", Type = "redeem" }, bank, null, null, null));
        Assert.Throws<BadRowException>(() => Validation.Recurring(new Recurring { Name = "x", EveryMonths = 4 }, bank, null, null, null));
        Assert.Throws<BadRowException>(() => Validation.Recurring(new Recurring { Name = "x", Link = "javascript:alert(1)" }, bank, null, null, null));
        Assert.Throws<BadRowException>(() => Validation.Recurring(new Recurring
        {
            Name = "x", FirstDue = DateOnly.Parse("2027-05-01"), EndsOn = DateOnly.Parse("2027-01-01"),
        }, bank, null, null, null));
    }
}
