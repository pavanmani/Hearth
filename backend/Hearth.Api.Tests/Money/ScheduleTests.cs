using Hearth.Api.Data;
using Hearth.Api.Money;

namespace Hearth.Api.Tests.Money;

public class ScheduleTests
{
    private static DateOnly D(string s) => DateOnly.Parse(s);

    private static Recurring Item(string firstDue, int? every = 1, string? endsOn = null, long? amount = 1000, string type = "expense",
        int remind = 3, bool active = true, bool autopay = false) => new()
    {
        Id = Guid.NewGuid(), Name = "Rent", Type = type, AmountPaise = amount, FirstDue = D(firstDue), EveryMonths = every,
        EndsOn = endsOn is null ? null : D(endsOn), RemindDays = remind, Active = active, Autopay = autopay, AccountId = Guid.NewGuid(),
    };

    private static Transaction Entry(Recurring item, string due, string status = "confirmed", long amount = 1000, string? date = null) => new()
    {
        Id = Guid.NewGuid(), RecurringId = item.Id, DueDate = D(due), Date = D(date ?? due), Status = status, AmountPaise = amount,
        Type = item.Type, AccountId = item.AccountId,
    };

    private static Func<Recurring, DateOnly> Since(string date) => _ => D(date);

    [Fact]
    public void Day_31_clamps_to_february_and_returns_to_31_in_march()
    {
        var dates = Schedule.DueDates(Item("2027-01-31"), D("2027-01-01"), D("2027-04-30")).ToList();
        Assert.Equal([D("2027-01-31"), D("2027-02-28"), D("2027-03-31"), D("2027-04-30")], dates);
    }

    [Fact]
    public void Leap_year_february_gets_the_29th()
    {
        var dates = Schedule.DueDates(Item("2028-01-30"), D("2028-02-01"), D("2028-03-31")).ToList();
        Assert.Equal([D("2028-02-29"), D("2028-03-30")], dates);
    }

    [Theory]
    [InlineData(2, new[] { "2026-11-15", "2027-01-15", "2027-03-15" })]
    [InlineData(3, new[] { "2026-11-15", "2027-02-15", "2027-05-15" })]
    [InlineData(6, new[] { "2026-11-15", "2027-05-15", "2027-11-15" })]
    [InlineData(12, new[] { "2026-11-15", "2027-11-15", "2028-11-15" })]
    public void Intervals_cross_year_ends(int every, string[] expected)
    {
        var dates = Schedule.DueDates(Item("2026-11-15", every), D("2026-01-01"), D(expected[^1])).ToList();
        Assert.Equal(expected.Select(D), dates);
    }

    [Fact]
    public void Stops_at_ends_on_and_one_off_has_one_date_and_inactive_none()
    {
        Assert.Equal(3, Schedule.DueDates(Item("2027-01-05", endsOn: "2027-03-05"), D("2027-01-01"), D("2027-12-31")).Count());
        Assert.Equal([D("2027-01-05")], Schedule.DueDates(Item("2027-01-05", every: null), D("2026-01-01"), D("2030-01-01")));
        Assert.Empty(Schedule.DueDates(Item("2027-01-05", active: false), D("2026-01-01"), D("2030-01-01")));
    }

    [Fact]
    public void Statuses_from_entries_and_dates()
    {
        var rent = Item("2027-01-01", remind: 3);
        var today = D("2027-03-29");
        var entries = new[] { Entry(rent, "2027-01-01"), Entry(rent, "2027-02-01", "skipped", 0) };

        var occ = Schedule.Occurrences([rent], entries, D("2027-01-01"), D("2027-05-31"), today, Since("2026-12-01"));

        Assert.Equal(["paid", "skipped", "overdue", "due", "upcoming"], occ.Select(o => o.Status));
        Assert.Equal(D("2027-04-01"), occ[3].DueDate);
    }

    [Fact]
    public void Dates_before_the_item_was_added_are_ignored()
    {
        var rent = Item("2027-01-01");
        var occ = Schedule.Occurrences([rent], [], D("2027-01-01"), D("2027-03-31"), D("2027-03-15"), Since("2027-02-20"));
        Assert.Equal([D("2027-03-01")], occ.Select(o => o.DueDate));
        Assert.Equal("overdue", occ.Single().Status);
    }

    [Fact]
    public void Entry_on_an_old_due_date_stays_as_history_after_the_due_day_changes()
    {
        var rent = Item("2027-01-01");
        var paidJan = Entry(rent, "2027-01-01");
        rent.FirstDue = D("2027-01-05"); // the due day moved from the 1st to the 5th

        var occ = Schedule.Occurrences([rent], [paidJan], D("2027-01-01"), D("2027-01-31"), D("2027-01-20"), Since("2026-12-01"));

        Assert.Contains(occ, o => o.DueDate == D("2027-01-01") && o.Status == "paid");
        Assert.Contains(occ, o => o.DueDate == D("2027-01-05") && o.Status == "overdue");
    }

    [Fact]
    public void Paused_items_keep_their_history_but_no_new_dates()
    {
        var rent = Item("2027-01-01", active: false);
        var occ = Schedule.Occurrences([rent], [Entry(rent, "2027-01-01")], D("2027-01-01"), D("2027-03-31"), D("2027-03-15"), Since("2026-12-01"));
        Assert.Equal("paid", occ.Single().Status);
    }

    [Fact]
    public void Groups_and_month_totals()
    {
        var today = D("2027-03-10");
        var rent = Item("2027-03-01", amount: 20_000_00);
        var phone = Item("2027-03-12", amount: 499_00);
        var power = Item("2027-03-25", amount: null);
        var salary = Item("2027-03-31", amount: 90_000_00, type: "income");
        var sip = Item("2027-04-05", amount: 5_000_00, type: "invest");
        var occ = Schedule.Occurrences([rent, phone, power, salary, sip], [Entry(rent, "2027-03-01", amount: 20_000_00, date: "2027-03-02")],
            D("2027-03-01"), D("2027-04-30"), today, Since("2027-01-01"));

        var g = Schedule.GroupForBills(occ, today);
        Assert.Equal([phone.Id], g.ThisWeek.Select(o => o.Item.Id));
        Assert.Equal([power.Id, salary.Id], g.LaterThisMonth.Select(o => o.Item.Id));
        Assert.Contains(g.NextMonth, o => o.Item.Id == sip.Id);
        Assert.Equal([rent.Id], g.PaidRecently.Select(o => o.Item.Id));

        var totals = Schedule.MonthTotalsFor(occ.Where(o => o.DueDate.Month == 3));
        Assert.Equal(new MonthTotals(499_00, 1, 20_000_00, 90_000_00, 0), totals);
    }

    [Fact]
    public void Autopost_picks_autopay_dates_up_to_today_without_entries()
    {
        var salary = Item("2027-01-31", amount: 90_000_00, type: "income", autopay: true);
        var manual = Item("2027-01-01");
        var entries = new[] { Entry(salary, "2027-01-31") };

        var due = Autopost.DueForAutopost([salary, manual], entries, D("2027-03-31"), Since("2027-01-01"));

        Assert.Equal([D("2027-02-28"), D("2027-03-31")], due.Select(o => o.DueDate));
        var entry = Autopost.EntryFor(due[0], 90_000_00, "unconfirmed");
        Assert.Equal(("income", "unconfirmed", salary.Id, D("2027-02-28")), (entry.Type, entry.Status, entry.RecurringId!.Value, entry.DueDate!.Value));
    }
}
