using Hearth.Api.Data;
using Hearth.Api.Money;

namespace Hearth.Api.Tests.Money;

public class LedgerTests
{
    private static DateOnly D(string s) => DateOnly.Parse(s);

    private static Account Acc(string kind, long opening = 0, string openedOn = "2027-01-01", int? statementDay = null, int? dueDay = null,
        long? limit = null) => new()
    {
        Id = Guid.NewGuid(), Name = kind, Kind = kind, OpeningBalancePaise = opening, OpeningDate = D(openedOn),
        StatementDay = statementDay, DueDay = dueDay, CreditLimitPaise = limit,
    };

    private static Transaction Tx(string type, long amount, Account account, string date, Account? to = null, Holding? holding = null,
        string status = "confirmed", Guid? category = null) => new()
    {
        Id = Guid.NewGuid(), Type = type, AmountPaise = amount, AccountId = account.Id, ToAccountId = to?.Id, HoldingId = holding?.Id,
        Date = D(date), Status = status, CategoryId = category,
    };

    [Fact]
    public void Balance_applies_every_type_and_skips_rows_before_opening_and_skipped_rows()
    {
        var bank = Acc("bank", 1_00_000_00, "2027-01-10");
        var card = Acc("card", -5_000_00);
        var fund = new Holding { Id = Guid.NewGuid() };
        var entries = new[]
        {
            Tx("expense", 500_00, bank, "2027-01-05"),          // before opening: inside the opening balance
            Tx("income", 90_000_00, bank, "2027-01-31"),
            Tx("expense", 1_200_00, bank, "2027-02-01"),
            Tx("transfer", 5_000_00, bank, "2027-02-02", to: card),
            Tx("invest", 10_000_00, bank, "2027-02-05", holding: fund),
            Tx("redeem", 2_000_00, bank, "2027-02-06", holding: fund),
            Tx("adjustment", -300_00, bank, "2027-02-07"),
            Tx("expense", 999_00, bank, "2027-02-08", status: "skipped"),
        };

        Assert.Equal(1_00_000_00 + 90_000_00 - 1_200_00 - 5_000_00 - 10_000_00 + 2_000_00 - 300_00, Ledger.Balance(bank, entries));
        Assert.Equal(0, Ledger.Balance(card, entries));
    }

    [Fact]
    public void Loan_payments_lower_what_is_owed()
    {
        var bank = Acc("bank", 50_000_00);
        var loan = Acc("loan", -5_00_000_00);
        var balance = Ledger.Balance(loan, [Tx("transfer", 20_000_00, bank, "2027-02-05", to: loan)]);
        Assert.Equal(-4_80_000_00, balance);
    }

    [Fact]
    public void Card_statement_counts_spends_to_the_statement_day_less_payments_after()
    {
        var bank = Acc("bank");
        var card = Acc("card", 0, "2027-01-01", statementDay: 5, dueDay: 25, limit: 1_00_000_00);
        var entries = new[]
        {
            Tx("expense", 3_000_00, card, "2027-02-20"),
            Tx("expense", 2_000_00, card, "2027-03-05"),  // on the statement day: in this statement
            Tx("expense", 1_000_00, card, "2027-03-06"),  // next cycle
            Tx("transfer", 1_500_00, bank, "2027-03-10", to: card),
        };

        var s = Ledger.Statement(card, entries, D("2027-03-12"))!;

        Assert.Equal(D("2027-03-05"), s.StatementDate);
        Assert.Equal(D("2027-03-25"), s.DueDate);
        Assert.Equal(5_000_00, s.StatementPaise);
        Assert.Equal(1_500_00, s.PaidSincePaise);
        Assert.Equal(3_500_00, s.AmountDuePaise);
        Assert.Equal(4_500_00, s.OwedPaise);
        Assert.Equal(95_500_00, s.AvailablePaise);
        Assert.False(s.Estimated);
    }

    [Fact]
    public void Card_statement_before_the_statement_day_uses_last_month_and_due_next_month_when_due_day_is_earlier()
    {
        var card = Acc("card", -2_000_00, "2027-01-01", statementDay: 20, dueDay: 8);
        var s = Ledger.Statement(card, [], D("2027-03-10"))!;
        Assert.Equal(D("2027-02-20"), s.StatementDate);
        Assert.Equal(D("2027-03-08"), s.DueDate);
        Assert.Equal(2_000_00, s.AmountDuePaise);
    }

    [Fact]
    public void Card_added_after_its_statement_closed_estimates_with_todays_balance()
    {
        var card = Acc("card", -7_000_00, "2027-03-08", statementDay: 5, dueDay: 25);
        var s = Ledger.Statement(card, [], D("2027-03-10"))!;
        Assert.True(s.Estimated);
        Assert.Equal(7_000_00, s.AmountDuePaise);
    }

    [Fact]
    public void Statement_day_31_clamps_in_short_months()
    {
        Assert.Equal(D("2027-02-28"), Ledger.LastDayOnOrBefore(31, D("2027-03-15")));
        Assert.Equal(D("2027-03-31"), Ledger.NextDayAfter(31, D("2027-03-01")));
        Assert.Equal(D("2027-04-30"), Ledger.NextDayAfter(31, D("2027-03-31")));
    }

    [Fact]
    public void Holding_summary_counts_sips_after_the_last_value_as_estimated()
    {
        var bank = Acc("bank");
        var fund = new Holding { Id = Guid.NewGuid(), OpeningInvestedPaise = 1_00_000_00 };
        var values = new[]
        {
            new HoldingValue { HoldingId = fund.Id, Date = D("2027-01-31"), ValuePaise = 1_10_000_00 },
            new HoldingValue { HoldingId = fund.Id, Date = D("2027-02-28"), ValuePaise = 1_25_000_00 },
        };
        var entries = new[]
        {
            Tx("invest", 10_000_00, bank, "2027-02-05", holding: fund),
            Tx("invest", 10_000_00, bank, "2027-03-05", holding: fund),
            Tx("redeem", 5_000_00, bank, "2027-03-06", holding: fund),
        };

        var s = Ledger.Summary(fund, values, entries);

        Assert.Equal(1_15_000_00, s.InvestedPaise);
        Assert.Equal(1_30_000_00, s.ValuePaise);
        Assert.True(s.Estimated);
        Assert.Equal(D("2027-02-28"), s.ValueDate);
        Assert.Equal(15_000_00, s.GainPaise);
    }

    [Fact]
    public void Holding_without_values_is_worth_what_was_invested()
    {
        var s = Ledger.Summary(new Holding { Id = Guid.NewGuid(), OpeningInvestedPaise = 50_000_00 }, [], []);
        Assert.Equal((50_000_00L, true, 0L), (s.ValuePaise, s.Estimated, s.GainPaise));
    }

    [Fact]
    public void Net_worth_adds_assets_and_subtracts_cards_and_loans()
    {
        var bank = Acc("bank");
        var cash = Acc("cash");
        var card = Acc("card");
        var loan = Acc("loan");
        var balances = new Dictionary<Guid, long> { [bank.Id] = 80_000_00, [cash.Id] = 2_000_00, [card.Id] = -12_000_00, [loan.Id] = -3_00_000_00 };
        var holdings = new[] { new HoldingSummary(0, 4_00_000_00, false, null, 0, null) };

        var n = Ledger.NetWorthOf([bank, cash, card, loan], balances, holdings);

        Assert.Equal(new NetWorth(1_70_000_00, 82_000_00, 4_00_000_00, -12_000_00, -3_00_000_00), n);
    }

    [Fact]
    public void Reconciling_a_loan_that_owes_more_files_interest()
    {
        var loan = Acc("loan");
        var interest = Guid.NewGuid();

        var adj = Ledger.ReconcileAdjustment(loan, -4_80_000_00, -4_83_000_00, D("2027-03-01"), interest)!;

        Assert.Equal(("adjustment", -3_000_00L, (Guid?)interest), (adj.Type, adj.AmountPaise, adj.CategoryId));
        Assert.Null(Ledger.ReconcileAdjustment(loan, 5, 5, D("2027-03-01"), interest));
        Assert.Null(Ledger.ReconcileAdjustment(Acc("bank"), 100, 50, D("2027-03-01"), interest)!.CategoryId);
    }
}
