using Hearth.Api.Api;
using Hearth.Api.Data;
using Microsoft.EntityFrameworkCore;

namespace Hearth.Api.Money;

/// <summary>Thrown when a money row doesn't exist; becomes a 404.</summary>
public class NotFoundException(string message) : Exception(message);

/// <summary>
/// The Money API's work: loads rows through EF, applies the pure rules (Schedule, Ledger,
/// Reports, Autopost, Validation) and returns ready-to-show views. One user's data is small, so
/// whole tables are read where balances need all of history.
/// </summary>
public sealed class MoneyService(HearthDb db, MoneyClock clock)
{
    private static readonly SemaphoreSlim AutopostLock = new(1, 1);

    public DateOnly Today => clock.Today;

    private DateOnly StartsOn(Recurring item) => clock.DateOf(item.CreatedAt);

    private T New<T>(T row) where T : IEntity
    {
        row.Id = Guid.CreateVersion7();
        if (row is IHasCreatedAt dated) dated.CreatedAt = clock.UtcNow;
        return row;
    }

    private static async Task<T> Find<T>(DbSet<T> set, Guid id, string what) where T : class =>
        await set.FindAsync(id) ?? throw new NotFoundException($"That {what} doesn't exist.");

    private Task<List<Transaction>> AllEntries() => db.Transactions.AsNoTracking().ToListAsync();

    /// <summary>Lookups for names in views.</summary>
    private sealed record Names(
        Dictionary<Guid, Account> Accounts, Dictionary<Guid, Holding> Holdings, Dictionary<Guid, Category> Categories)
    {
        public string Account(Guid id) => Accounts.TryGetValue(id, out var a) ? a.Name : "?";
        public string? Account(Guid? id) => id is { } x ? Account(x) : null;
        public string? Holding(Guid? id) => id is { } x && Holdings.TryGetValue(x, out var h) ? h.Name : null;
        public Category? Category(Guid? id) => id is { } x && Categories.TryGetValue(x, out var c) ? c : null;
    }

    private async Task<Names> LoadNames() => new(
        await db.Accounts.AsNoTracking().ToDictionaryAsync(a => a.Id),
        await db.Holdings.AsNoTracking().ToDictionaryAsync(h => h.Id),
        await db.Categories.AsNoTracking().ToDictionaryAsync(c => c.Id));

    // ---------------------------------------------------------------- Autopost

    /// <summary>
    /// Enters every autopay occurrence due by today that has no entry yet, as unconfirmed. Runs
    /// before the views that show balances or bills (and before the nightly reminder), so no
    /// background timer is needed. Idempotent; the lock stops two requests posting the same row.
    /// </summary>
    public async Task<int> AutopostAsync()
    {
        await AutopostLock.WaitAsync();
        try
        {
            var items = await db.Recurring.AsNoTracking().Where(r => r.Autopay && r.Active).ToListAsync();
            if (items.Count == 0) return 0;
            var linked = await db.Transactions.AsNoTracking().Where(t => t.RecurringId != null).ToListAsync();
            var due = Autopost.DueForAutopost(items, linked, Today, StartsOn);
            if (due.Count == 0) return 0;

            var accounts = await db.Accounts.AsNoTracking().ToDictionaryAsync(a => a.Id);
            List<Transaction>? all = null;
            var posted = 0;
            foreach (var o in due)
            {
                if (!accounts.TryGetValue(o.Item.AccountId, out var from) || from.Archived || o.DueDate < from.OpeningDate) continue;
                var amount = o.Item.AmountPaise;
                if (amount is null && o.Item.ToAccountId is { } toId && accounts.TryGetValue(toId, out var card) && card.Kind == "card")
                {
                    all ??= await AllEntries();
                    amount = Ledger.Statement(card, all, Today)?.AmountDuePaise;
                }
                if (amount is not > 0) continue; // unknown amount: it stays due for the user to pay by hand
                db.Transactions.Add(New(Autopost.EntryFor(o, amount.Value, "unconfirmed")));
                posted++;
            }
            await db.SaveChangesAsync();
            return posted;
        }
        finally
        {
            AutopostLock.Release();
        }
    }

    // ---------------------------------------------------------------- Accounts

    private static AccountView View(Account a, long balance, List<Transaction> entries, DateOnly today)
    {
        var liability = AccountKinds.IsLiability(a.Kind);
        return new AccountView(
            a.Id, a.Name, a.Kind, a.Institution, a.Last4,
            liability ? -a.OpeningBalancePaise : a.OpeningBalancePaise, a.OpeningDate,
            a.CreditLimitPaise, a.StatementDay, a.DueDay, a.Archived, a.SortOrder, a.Notes,
            balance, liability ? Math.Max(0, -balance) : null,
            a.Kind == "card" ? Ledger.Statement(a, entries, today) : null);
    }

    public async Task<List<AccountView>> AccountsAsync()
    {
        await AutopostAsync();
        var accounts = await db.Accounts.AsNoTracking().ToListAsync();
        var entries = await AllEntries();
        return accounts
            .OrderBy(a => a.Archived).ThenBy(a => Array.IndexOf(AccountKinds.All, a.Kind)).ThenBy(a => a.SortOrder).ThenBy(a => a.Name)
            .Select(a => View(a, Ledger.Balance(a, entries), entries, Today))
            .ToList();
    }

    public async Task<AccountView> AccountAsync(Guid id)
    {
        await AutopostAsync();
        var a = await Find(db.Accounts, id, "account");
        var entries = await AllEntries();
        return View(a, Ledger.Balance(a, entries), entries, Today);
    }

    private void Apply(Account a, AccountInput i)
    {
        a.Name = i.Name;
        a.Kind = i.Kind;
        a.Institution = i.Institution;
        a.Last4 = i.Last4;
        a.OpeningBalancePaise = AccountKinds.IsLiability(i.Kind) ? -i.OpeningAmountPaise : i.OpeningAmountPaise;
        a.OpeningDate = i.OpeningDate ?? (a.OpeningDate == default ? Today : a.OpeningDate);
        a.CreditLimitPaise = i.CreditLimitPaise;
        a.StatementDay = i.StatementDay;
        a.DueDay = i.DueDay;
        a.Archived = i.Archived;
        a.SortOrder = i.SortOrder;
        a.Notes = i.Notes;
        Validation.Account(a);
    }

    public async Task<AccountView> CreateAccountAsync(AccountInput input)
    {
        var a = New(new Account());
        Apply(a, input);
        db.Accounts.Add(a);
        if (input.CreateBillFromAccountId is { } payFrom)
        {
            if (a.Kind != "card" || a.DueDay is not { } dueDay)
                throw new BadRowException("Only a card with a due day can get a monthly bill.");
            var from = await db.Accounts.FindAsync(payFrom);
            var bill = New(new Recurring
            {
                Name = $"{a.Name} bill", Type = "transfer", AccountId = payFrom, ToAccountId = a.Id,
                FirstDue = Ledger.NextDayAfter(dueDay, Today.AddDays(-1)), EveryMonths = 1,
            });
            Validation.Recurring(bill, from, a, null, null);
            db.Recurring.Add(bill);
        }
        await db.SaveChangesAsync();
        return await AccountAsync(a.Id);
    }

    public async Task<AccountView> UpdateAccountAsync(Guid id, AccountInput input)
    {
        var a = await Find(db.Accounts, id, "account");
        Apply(a, input);
        await db.SaveChangesAsync();
        return await AccountAsync(id);
    }

    /// <summary>Deletes an unused account; one with entries or recurring items is archived instead, keeping its history.</summary>
    public async Task<DeleteResult> DeleteAccountAsync(Guid id)
    {
        var a = await db.Accounts.FindAsync(id);
        if (a is null) return new DeleteResult(false, false);
        var used = await db.Transactions.AnyAsync(t => t.AccountId == id || t.ToAccountId == id)
                   || await db.Recurring.AnyAsync(r => r.AccountId == id || r.ToAccountId == id);
        if (used) a.Archived = true;
        else db.Accounts.Remove(a);
        await db.SaveChangesAsync();
        return new DeleteResult(!used, used);
    }

    /// <summary>Brings the account to its real balance with an adjustment entry (none if it already matches).</summary>
    public async Task<ReconcileResult> ReconcileAsync(Guid id, ReconcileInput input)
    {
        await AutopostAsync();
        var a = await Find(db.Accounts, id, "account");
        if (a.Kind == "loan" && input.ActualPaise < 0)
            throw new BadRowException("Enter what you still owe on the loan, as a positive amount.");
        var entries = await AllEntries();
        var actual = AccountKinds.IsLiability(a.Kind) ? -input.ActualPaise : input.ActualPaise;
        var interest = await db.Categories.Where(c => c.Key == "loan_interest" && !c.Archived).Select(c => (Guid?)c.Id).FirstOrDefaultAsync();
        var adjustment = Ledger.ReconcileAdjustment(a, Ledger.Balance(a, entries), actual, input.Date ?? Today, interest);
        EntryView? view = null;
        if (adjustment is not null)
        {
            if (adjustment.Date < a.OpeningDate)
                throw new BadRowException("Reconcile on or after the account's opening date.");
            db.Transactions.Add(New(adjustment));
            await db.SaveChangesAsync();
            view = await EntryAsync(adjustment.Id);
        }
        return new ReconcileResult(await AccountAsync(id), view);
    }

    // ---------------------------------------------------------------- Categories

    public async Task<List<CategoryView>> CategoriesAsync()
    {
        var all = await db.Categories.AsNoTracking().ToListAsync();
        var counts = await db.Transactions.Where(t => t.CategoryId != null)
            .GroupBy(t => t.CategoryId!.Value)
            .Select(g => new { g.Key, Count = g.Count() })
            .ToDictionaryAsync(x => x.Key, x => x.Count);
        CategoryView ViewOf(Category c) => new(
            c.Id, c.Name, c.Kind, c.ParentId, c.Archived, c.SortOrder, counts.GetValueOrDefault(c.Id),
            all.Where(x => x.ParentId == c.Id).OrderBy(x => x.SortOrder).ThenBy(x => x.Name).Select(ViewOf).ToList());
        return all.Where(c => c.ParentId is null)
            .OrderBy(c => c.Kind == "income").ThenBy(c => c.SortOrder).ThenBy(c => c.Name)
            .Select(ViewOf)
            .ToList();
    }

    private async Task ApplyAsync(Category c, CategoryInput i, bool isNew)
    {
        var parent = i.ParentId is { } pid ? await db.Categories.FindAsync(pid) : null;
        var kind = i.Kind ?? parent?.Kind ?? (isNew ? "expense" : c.Kind);
        if (!isNew && kind != c.Kind && await db.Transactions.AnyAsync(t => t.CategoryId == c.Id))
            throw new BadRowException("This category has entries, so it can't switch between spending and income.");
        c.Name = i.Name;
        c.Kind = kind;
        c.ParentId = i.ParentId;
        c.Archived = i.Archived;
        if (i.SortOrder is { } order) c.SortOrder = order;
        var hasChildren = !isNew && await db.Categories.AnyAsync(x => x.ParentId == c.Id);
        Validation.Category(c, parent, hasChildren);
    }

    public async Task<CategoryView> CreateCategoryAsync(CategoryInput input)
    {
        var c = New(new Category());
        if (input.SortOrder is null)
            c.SortOrder = (await db.Categories.Where(x => x.ParentId == input.ParentId).MaxAsync(x => (int?)x.SortOrder) ?? 0) + 1;
        await ApplyAsync(c, input, isNew: true);
        db.Categories.Add(c);
        await db.SaveChangesAsync();
        return (await CategoriesAsync()).SelectMany(x => x.Children.Prepend(x)).Single(x => x.Id == c.Id);
    }

    public async Task<CategoryView> UpdateCategoryAsync(Guid id, CategoryInput input)
    {
        var c = await Find(db.Categories, id, "category");
        await ApplyAsync(c, input, isNew: false);
        if (c.Archived && c.ParentId is null)
            await db.Categories.Where(x => x.ParentId == id).ForEachAsync(x => x.Archived = true);
        await db.SaveChangesAsync();
        return (await CategoriesAsync()).SelectMany(x => x.Children.Prepend(x)).Single(x => x.Id == id);
    }

    /// <summary>Deletes an unused category; one in use (or with subcategories) is archived with its subcategories.</summary>
    public async Task<DeleteResult> DeleteCategoryAsync(Guid id)
    {
        var c = await db.Categories.FindAsync(id);
        if (c is null) return new DeleteResult(false, false);
        var children = await db.Categories.Where(x => x.ParentId == id).ToListAsync();
        var used = await db.Transactions.AnyAsync(t => t.CategoryId == id)
                   || await db.Recurring.AnyAsync(r => r.CategoryId == id)
                   || children.Count > 0;
        if (used)
        {
            c.Archived = true;
            children.ForEach(x => x.Archived = true);
        }
        else db.Categories.Remove(c);
        await db.SaveChangesAsync();
        return new DeleteResult(!used, used);
    }

    // ---------------------------------------------------------------- Entries

    private static string FlowOf(Transaction t) => t.Type switch
    {
        "income" or "redeem" => "in",
        "transfer" => "move",
        "adjustment" => t.AmountPaise >= 0 ? "in" : "out",
        _ => "out",
    };

    private static EntryView View(Transaction t, Names n)
    {
        var cat = n.Category(t.CategoryId);
        var parent = n.Category(cat?.ParentId);
        return new EntryView(
            t.Id, t.Date, t.Type, t.AmountPaise, FlowOf(t),
            t.AccountId, n.Account(t.AccountId), t.ToAccountId, n.Account(t.ToAccountId),
            t.HoldingId, n.Holding(t.HoldingId), t.CategoryId, cat?.Name, parent?.Name,
            t.Tags, t.Payee, t.Note, t.RecurringId, t.DueDate, t.Status, t.CreatedAt);
    }

    public async Task<EntryView> EntryAsync(Guid id)
    {
        var t = await db.Transactions.AsNoTracking().FirstOrDefaultAsync(x => x.Id == id)
                ?? throw new NotFoundException("That entry doesn't exist.");
        return View(t, await LoadNames());
    }

    public sealed record EntryQuery(
        string? Month, Guid? AccountId, Guid? CategoryId, string? Tag, string? Type, string? Q, string? Status, int Cursor, int Limit);

    /// <summary>Activity: newest first, grouped by day, with the filtered set's spending and income.</summary>
    public async Task<EntryPage> EntriesAsync(EntryQuery q)
    {
        await AutopostAsync();
        IQueryable<Transaction> query = db.Transactions.AsNoTracking();
        if (q.Month is not null)
        {
            var (from, to) = MonthRange(q.Month);
            query = query.Where(t => t.Date >= from && t.Date <= to);
        }
        if (q.AccountId is { } acc) query = query.Where(t => t.AccountId == acc || t.ToAccountId == acc);
        if (q.Type is { Length: > 0 } type) query = query.Where(t => t.Type == type);
        query = q.Status is { Length: > 0 } status ? query.Where(t => t.Status == status) : query.Where(t => t.Status != "skipped");

        var names = await LoadNames();
        var rows = await query.OrderByDescending(t => t.Date).ThenByDescending(t => t.Id).ToListAsync();
        if (q.CategoryId is { } cid)
            rows = rows.Where(t => t.CategoryId == cid || names.Category(t.CategoryId)?.ParentId == cid).ToList();
        if (q.Tag is { Length: > 0 } tag)
        {
            var normal = Validation.NormalizeTags([tag]).FirstOrDefault();
            rows = rows.Where(t => normal is not null && t.Tags.Contains(normal)).ToList();
        }
        if (q.Q is { Length: > 0 } text)
        {
            var needle = text.Trim();
            bool Has(string? s) => s is not null && s.Contains(needle, StringComparison.OrdinalIgnoreCase);
            rows = rows.Where(t => Has(t.Payee) || Has(t.Note) || Has(names.Category(t.CategoryId)?.Name)
                                   || t.Tags.Any(Has) || Has(names.Account(t.AccountId))).ToList();
        }

        var limit = Math.Clamp(q.Limit, 1, 200);
        var cursor = Math.Max(0, q.Cursor);
        var page = rows.Skip(cursor).Take(limit).ToList();
        var days = page.GroupBy(t => t.Date)
            .Select(g => new DayGroup(g.Key, g.Sum(Reports.SpendOf), g.Sum(Reports.IncomeOf), g.Select(t => View(t, names)).ToList()))
            .ToList();
        int? next = cursor + limit < rows.Count ? cursor + limit : null;
        return new EntryPage(days, next, rows.Count, rows.Sum(Reports.SpendOf), rows.Sum(Reports.IncomeOf));
    }

    private async Task ValidateAsync(Transaction t, bool newMoney)
    {
        var account = await db.Accounts.FindAsync(t.AccountId);
        var to = t.ToAccountId is { } toId ? await db.Accounts.FindAsync(toId) : null;
        var holding = t.HoldingId is { } hid ? await db.Holdings.FindAsync(hid) : null;
        var category = t.CategoryId is { } cid ? await db.Categories.FindAsync(cid) : null;
        if (t.ToAccountId is not null && to is null) throw new BadRowException("That 'to' account doesn't exist.");
        if (t.HoldingId is not null && holding is null) throw new BadRowException("That investment doesn't exist.");
        if (t.CategoryId is not null && category is null) throw new BadRowException("That category doesn't exist.");
        Validation.Entry(t, account, to, holding, category, newMoney);
        if (account is not null && t.Date < account.OpeningDate)
            throw new BadRowException($"'{account.Name}' starts on {account.OpeningDate:d MMM yyyy}: earlier entries are inside its opening balance.");
    }

    private static void Apply(Transaction t, EntryInput i, DateOnly today)
    {
        t.Date = i.Date ?? today;
        t.Type = i.Type;
        t.AmountPaise = i.AmountPaise;
        t.AccountId = i.AccountId;
        t.ToAccountId = i.ToAccountId;
        t.HoldingId = i.HoldingId;
        t.CategoryId = i.CategoryId;
        t.Tags = i.Tags ?? [];
        t.Payee = i.Payee;
        t.Note = i.Note;
    }

    public async Task<EntryView> CreateEntryAsync(EntryInput input)
    {
        if (input.Type == "adjustment") throw new BadRowException("Adjustments are made by reconciling an account.");
        var t = New(new Transaction());
        Apply(t, input, Today);
        await ValidateAsync(t, newMoney: true);
        db.Transactions.Add(t);
        await db.SaveChangesAsync();
        return await EntryAsync(t.Id);
    }

    /// <summary>Edits an entry. Editing an auto-posted (unconfirmed) entry confirms it: the user has checked it.</summary>
    public async Task<EntryView> UpdateEntryAsync(Guid id, EntryInput input)
    {
        var t = await Find(db.Transactions, id, "entry");
        if (t.Status == "skipped") throw new BadRowException("This occurrence was skipped. Undo the skip instead.");
        if ((t.Type == "adjustment") != (input.Type == "adjustment"))
            throw new BadRowException("An adjustment stays an adjustment; delete it and add an entry instead.");
        if (t.RecurringId is not null && input.Type != t.Type)
            throw new BadRowException("This entry pays a recurring item, so its type can't change.");
        var moved = t.AccountId != input.AccountId || t.ToAccountId != input.ToAccountId;
        Apply(t, input, t.Date);
        t.Status = "confirmed";
        await ValidateAsync(t, newMoney: moved);
        await db.SaveChangesAsync();
        return await EntryAsync(id);
    }

    public async Task DeleteEntryAsync(Guid id)
    {
        var t = await db.Transactions.FindAsync(id);
        if (t is null) return;
        db.Transactions.Remove(t);
        await db.SaveChangesAsync();
    }

    public async Task<List<TagCount>> TagsAsync()
    {
        var lists = await db.Transactions.AsNoTracking().Select(t => t.Tags).ToListAsync();
        lists.AddRange(await db.Recurring.AsNoTracking().Select(r => r.Tags).ToListAsync());
        return lists.SelectMany(x => x)
            .GroupBy(x => x)
            .Select(g => new TagCount(g.Key, g.Count()))
            .OrderByDescending(x => x.Count).ThenBy(x => x.Tag)
            .ToList();
    }

    // ---------------------------------------------------------------- Recurring

    private RecurringView View(Recurring r, Names n, List<Transaction> linked)
    {
        var next = Schedule.Occurrences([r], linked, DateOnly.MinValue, Today.AddYears(2), Today, StartsOn)
            .FirstOrDefault(o => !OccurrenceStatus.IsSettled(o.Status));
        return new RecurringView(
            r.Id, r.Name, r.Type, r.AmountPaise, r.AccountId, n.Account(r.AccountId), r.ToAccountId, n.Account(r.ToAccountId),
            r.HoldingId, n.Holding(r.HoldingId), r.CategoryId, n.Category(r.CategoryId)?.Name, r.Tags,
            r.FirstDue, r.EveryMonths, r.EndsOn, r.RemindDays, r.Autopay, r.Active, r.Link, r.Notes,
            next?.DueDate, next?.Status);
    }

    private Task<List<Transaction>> LinkedEntries() => db.Transactions.AsNoTracking().Where(t => t.RecurringId != null).ToListAsync();

    public async Task<List<RecurringView>> RecurringListAsync()
    {
        await AutopostAsync();
        var names = await LoadNames();
        var linked = await LinkedEntries();
        var items = await db.Recurring.AsNoTracking().ToListAsync();
        return items.OrderByDescending(r => r.Active).ThenBy(r => r.Name).Select(r => View(r, names, linked)).ToList();
    }

    public async Task<RecurringDetail> RecurringAsync(Guid id)
    {
        await AutopostAsync();
        var r = await db.Recurring.AsNoTracking().FirstOrDefaultAsync(x => x.Id == id)
                ?? throw new NotFoundException("That recurring item doesn't exist.");
        var names = await LoadNames();
        var linked = await db.Transactions.AsNoTracking().Where(t => t.RecurringId == id).ToListAsync();
        var history = linked.OrderByDescending(t => t.DueDate).Select(t => View(t, names)).ToList();
        return new RecurringDetail(View(r, names, linked), history, CalendarLink.For(r));
    }

    private async Task ApplyAsync(Recurring r, RecurringInput i)
    {
        r.Name = i.Name;
        r.Type = i.Type;
        r.AmountPaise = i.AmountPaise;
        r.AccountId = i.AccountId;
        r.ToAccountId = i.ToAccountId;
        r.HoldingId = i.HoldingId;
        r.CategoryId = i.CategoryId;
        r.Tags = i.Tags ?? [];
        r.FirstDue = i.FirstDue == default ? Today : i.FirstDue;
        r.EveryMonths = i.EveryMonths;
        r.EndsOn = i.EndsOn;
        r.RemindDays = i.RemindDays;
        r.Autopay = i.Autopay;
        r.Active = i.Active;
        r.Link = i.Link;
        r.Notes = i.Notes;
        var account = await db.Accounts.FindAsync(r.AccountId);
        var to = r.ToAccountId is { } toId ? await db.Accounts.FindAsync(toId) : null;
        var holding = r.HoldingId is { } hid ? await db.Holdings.FindAsync(hid) : null;
        var category = r.CategoryId is { } cid ? await db.Categories.FindAsync(cid) : null;
        if (r.ToAccountId is not null && to is null) throw new BadRowException("That 'to' account doesn't exist.");
        if (r.HoldingId is not null && holding is null) throw new BadRowException("That investment doesn't exist.");
        if (r.CategoryId is not null && category is null) throw new BadRowException("That category doesn't exist.");
        Validation.Recurring(r, account, to, holding, category);
    }

    public async Task<RecurringDetail> CreateRecurringAsync(RecurringInput input)
    {
        var r = New(new Recurring());
        await ApplyAsync(r, input);
        db.Recurring.Add(r);
        await db.SaveChangesAsync();
        return await RecurringAsync(r.Id);
    }

    public async Task<RecurringDetail> UpdateRecurringAsync(Guid id, RecurringInput input)
    {
        var r = await Find(db.Recurring, id, "recurring item");
        await ApplyAsync(r, input);
        await db.SaveChangesAsync();
        return await RecurringAsync(id);
    }

    /// <summary>Deletes the item. Its paid entries stay in the ledger (unlinked); skipped markers go with it.</summary>
    public async Task DeleteRecurringAsync(Guid id)
    {
        var r = await db.Recurring.FindAsync(id);
        if (r is null) return;
        db.Transactions.RemoveRange(await db.Transactions.Where(t => t.RecurringId == id && t.Status == "skipped").ToListAsync());
        db.Recurring.Remove(r);
        await db.SaveChangesAsync();
    }

    // ---------------------------------------------------------------- Bills

    private sealed record BillContext(
        List<Recurring> Items, List<Transaction> Entries, Names Names, Dictionary<Guid, long> SuggestedByItem);

    private async Task<BillContext> LoadBills()
    {
        await AutopostAsync();
        var items = await db.Recurring.AsNoTracking().ToListAsync();
        var entries = await AllEntries();
        var names = await LoadNames();
        var suggested = new Dictionary<Guid, long>();
        foreach (var item in items.Where(i => i.AmountPaise is null && i.ToAccountId is not null))
            if (names.Accounts.TryGetValue(item.ToAccountId!.Value, out var card) && card.Kind == "card"
                && Ledger.Statement(card, entries, Today) is { } s)
                suggested[item.Id] = s.AmountDuePaise;
        return new BillContext(items, entries, names, suggested);
    }

    private List<Occurrence> OccurrencesOf(BillContext c, DateOnly to) =>
        Schedule.Occurrences(c.Items, c.Entries, DateOnly.MinValue, to, Today, StartsOn);

    private static OccurrenceView View(Occurrence o, BillContext c)
    {
        long? suggested = c.SuggestedByItem.TryGetValue(o.Item.Id, out var s) ? s : null;
        return new OccurrenceView(
            o.Item.Id, o.Item.Name, o.Item.Type, o.DueDate, o.Status,
            o.Entry?.AmountPaise ?? o.Item.AmountPaise, suggested, o.Item.AmountPaise is null, o.Item.Autopay,
            o.Entry?.AccountId ?? o.Item.AccountId, c.Names.Account(o.Entry?.AccountId ?? o.Item.AccountId),
            c.Names.Account(o.Item.ToAccountId), o.Entry?.Id, o.Entry?.Date, o.Item.Link);
    }

    public async Task<BillsView> BillsAsync()
    {
        var c = await LoadBills();
        var monthStart = new DateOnly(Today.Year, Today.Month, 1);
        var nextMonthEnd = monthStart.AddMonths(2).AddDays(-1);
        var occ = OccurrencesOf(c, nextMonthEnd);
        var g = Schedule.GroupForBills(occ, Today);
        var totals = Schedule.MonthTotalsFor(occ.Where(o => o.DueDate >= monthStart && o.DueDate < monthStart.AddMonths(1)));
        List<OccurrenceView> V(IEnumerable<Occurrence> xs) => xs.Select(o => View(o, c)).ToList();
        return new BillsView(monthStart.ToString("yyyy-MM"), totals,
            V(g.Overdue), V(g.Unconfirmed), V(g.ThisWeek), V(g.LaterThisMonth), V(g.NextMonth), V(g.PaidRecently));
    }

    /// <summary>
    /// What needs the user: overdue, due within each item's reminder window, and auto-posted
    /// entries still unconfirmed 3 days after their date. Overdue first.
    /// </summary>
    public async Task<List<OccurrenceView>> AttentionAsync()
    {
        var c = await LoadBills();
        return AttentionOf(c).Select(o => View(o, c)).ToList();
    }

    private List<Occurrence> AttentionOf(BillContext c)
    {
        var maxRemind = c.Items.Count == 0 ? 0 : c.Items.Max(i => i.RemindDays);
        return OccurrencesOf(c, Today.AddDays(maxRemind))
            .Where(o => o.Status is OccurrenceStatus.Overdue or OccurrenceStatus.Due
                        || (o.Status == OccurrenceStatus.Unconfirmed && o.DueDate <= Today.AddDays(-3)))
            .OrderBy(o => o.Status switch { OccurrenceStatus.Overdue => 0, OccurrenceStatus.Unconfirmed => 1, _ => 2 })
            .ThenBy(o => o.DueDate)
            .ToList();
    }

    private async Task<(Recurring Item, Transaction? Entry)> OccurrenceAsync(Guid recurringId, DateOnly due)
    {
        var item = await db.Recurring.AsNoTracking().FirstOrDefaultAsync(r => r.Id == recurringId)
                   ?? throw new NotFoundException("That recurring item doesn't exist.");
        var entry = await db.Transactions.FirstOrDefaultAsync(t => t.RecurringId == recurringId && t.DueDate == due);
        if (entry is null && !Schedule.IsDueDate(item, due))
            throw new BadRowException($"'{item.Name}' isn't due on {due:d MMM yyyy}.");
        return (item, entry);
    }

    /// <summary>Marks an occurrence paid (or received): creates the ledger entry, or confirms and corrects an auto-posted one.</summary>
    public async Task<EntryView> PayAsync(Guid recurringId, DateOnly due, PayInput input)
    {
        var (item, entry) = await OccurrenceAsync(recurringId, due);
        if (entry is { Status: "confirmed" }) throw new BadRowException("This is already marked paid.");
        var amount = input.AmountPaise ?? (entry is { Status: "unconfirmed" } ? entry.AmountPaise : item.AmountPaise);
        if (amount is null or 0 && item.ToAccountId is { } toId && await db.Accounts.FindAsync(toId) is { Kind: "card" } card)
            amount = Ledger.Statement(card, await AllEntries(), Today)?.AmountDuePaise;
        if (amount is not > 0) throw new BadRowException("Enter the amount paid.");

        var row = entry ?? New(new Transaction());
        var fresh = Autopost.EntryFor(new Occurrence(item, due, OccurrenceStatus.Due, null), amount.Value, "confirmed",
            input.Date ?? Today, input.AccountId);
        row.Date = fresh.Date;
        row.Type = fresh.Type;
        row.AmountPaise = fresh.AmountPaise;
        row.AccountId = fresh.AccountId;
        row.ToAccountId = fresh.ToAccountId;
        row.HoldingId = fresh.HoldingId;
        row.CategoryId ??= fresh.CategoryId;
        if (row.Tags.Count == 0) row.Tags = fresh.Tags;
        row.Payee ??= fresh.Payee;
        row.RecurringId = item.Id;
        row.DueDate = due;
        row.Status = "confirmed";
        await ValidateAsync(row, newMoney: true);
        if (entry is null) db.Transactions.Add(row);
        await db.SaveChangesAsync();
        return await EntryAsync(row.Id);
    }

    /// <summary>Marks an occurrence as not happening this time. An unconfirmed auto-post becomes skipped ("didn't happen").</summary>
    public async Task SkipAsync(Guid recurringId, DateOnly due)
    {
        var (item, entry) = await OccurrenceAsync(recurringId, due);
        if (entry is { Status: "confirmed" }) throw new BadRowException("This is already paid. Undo the payment first.");
        var row = entry ?? New(new Transaction
        {
            Date = due, Type = item.Type, AccountId = item.AccountId, ToAccountId = item.ToAccountId,
            HoldingId = item.HoldingId, RecurringId = item.Id, DueDate = due, Payee = item.Name,
        });
        row.Status = "skipped";
        row.AmountPaise = 0;
        if (entry is null) db.Transactions.Add(row);
        await db.SaveChangesAsync();
    }

    /// <summary>Confirms an auto-posted entry, optionally correcting its amount.</summary>
    public async Task<EntryView> ConfirmAsync(Guid recurringId, DateOnly due, PayInput input)
    {
        var (_, entry) = await OccurrenceAsync(recurringId, due);
        if (entry is not { Status: "unconfirmed" }) throw new BadRowException("There's nothing waiting to be confirmed here.");
        return await PayAsync(recurringId, due, input with { AmountPaise = input.AmountPaise ?? entry.AmountPaise, Date = input.Date ?? entry.Date });
    }

    /// <summary>Removes the occurrence's entry (paid, skipped or unconfirmed). An autopay item's past date is posted again as unconfirmed.</summary>
    public async Task UndoAsync(Guid recurringId, DateOnly due)
    {
        var entry = await db.Transactions.FirstOrDefaultAsync(t => t.RecurringId == recurringId && t.DueDate == due);
        if (entry is null) return;
        db.Transactions.Remove(entry);
        await db.SaveChangesAsync();
    }

    // ---------------------------------------------------------------- Holdings

    private static HoldingView View(Holding h, HoldingSummary s) =>
        new(h.Id, h.Name, h.Kind, h.Institution, h.OpeningInvestedPaise, h.MaturityDate, h.Archived, h.Notes, s);

    public async Task<HoldingsView> HoldingsAsync()
    {
        await AutopostAsync();
        var holdings = await db.Holdings.AsNoTracking().ToListAsync();
        var values = await db.HoldingValues.AsNoTracking().ToListAsync();
        var entries = await db.Transactions.AsNoTracking().Where(t => t.HoldingId != null).ToListAsync();
        var views = holdings
            .OrderBy(h => h.Archived).ThenBy(h => h.Name)
            .Select(h => View(h, Ledger.Summary(h, values, entries)))
            .ToList();
        var live = views.Where(v => !v.Archived).Select(v => v.Summary).ToList();
        return new HoldingsView(live.Sum(s => s.InvestedPaise), live.Sum(s => s.ValuePaise), live.Sum(s => s.GainPaise), views);
    }

    public async Task<HoldingDetail> HoldingAsync(Guid id)
    {
        await AutopostAsync();
        var h = await db.Holdings.AsNoTracking().FirstOrDefaultAsync(x => x.Id == id)
                ?? throw new NotFoundException("That investment doesn't exist.");
        var values = await db.HoldingValues.AsNoTracking().Where(v => v.HoldingId == id).ToListAsync();
        var entries = await db.Transactions.AsNoTracking().Where(t => t.HoldingId == id).ToListAsync();
        var names = await LoadNames();
        var linked = await LinkedEntries();
        var sips = await db.Recurring.AsNoTracking().Where(r => r.HoldingId == id).ToListAsync();
        return new HoldingDetail(
            View(h, Ledger.Summary(h, values, entries)),
            values.OrderByDescending(v => v.Date).Select(v => new HoldingValueView(v.Date, v.ValuePaise)).ToList(),
            entries.Where(e => e.Status != "skipped").OrderByDescending(e => e.Date).ThenByDescending(e => e.Id).Select(e => View(e, names)).ToList(),
            sips.Select(r => View(r, names, linked)).ToList());
    }

    private static void Apply(Holding h, HoldingInput i)
    {
        h.Name = i.Name;
        h.Kind = i.Kind;
        h.Institution = i.Institution;
        h.OpeningInvestedPaise = i.OpeningInvestedPaise;
        h.MaturityDate = i.MaturityDate;
        h.Archived = i.Archived;
        h.Notes = i.Notes;
        Validation.Holding(h);
    }

    public async Task<HoldingDetail> CreateHoldingAsync(HoldingInput input)
    {
        var h = New(new Holding());
        Apply(h, input);
        db.Holdings.Add(h);
        await db.SaveChangesAsync();
        return await HoldingAsync(h.Id);
    }

    public async Task<HoldingDetail> UpdateHoldingAsync(Guid id, HoldingInput input)
    {
        var h = await Find(db.Holdings, id, "investment");
        Apply(h, input);
        await db.SaveChangesAsync();
        return await HoldingAsync(id);
    }

    /// <summary>Deletes an unused holding (with its values); one with entries or SIPs is archived instead.</summary>
    public async Task<DeleteResult> DeleteHoldingAsync(Guid id)
    {
        var h = await db.Holdings.FindAsync(id);
        if (h is null) return new DeleteResult(false, false);
        var used = await db.Transactions.AnyAsync(t => t.HoldingId == id) || await db.Recurring.AnyAsync(r => r.HoldingId == id);
        if (used) h.Archived = true;
        else db.Holdings.Remove(h);
        await db.SaveChangesAsync();
        return new DeleteResult(!used, used);
    }

    /// <summary>Records the holding's value on a day (replacing that day's value if there was one).</summary>
    public async Task<HoldingDetail> SetValueAsync(Guid id, ValueInput input)
    {
        await Find(db.Holdings, id, "investment");
        if (input.ValuePaise < 0) throw new BadRowException("The value can't be negative.");
        var date = input.Date ?? Today;
        if (date > Today) throw new BadRowException("A value can't be for a future date.");
        var row = await db.HoldingValues.FirstOrDefaultAsync(v => v.HoldingId == id && v.Date == date);
        if (row is null) db.HoldingValues.Add(New(new HoldingValue { HoldingId = id, Date = date, ValuePaise = input.ValuePaise }));
        else row.ValuePaise = input.ValuePaise;
        await db.SaveChangesAsync();
        return await HoldingAsync(id);
    }

    /// <summary>The day so far, for the nightly reminder: spending, what to confirm, what's overdue or due tomorrow.</summary>
    public async Task<Push.DailySummary> DailySummaryAsync()
    {
        var c = await LoadBills();
        var today = c.Entries.Where(e => e.Date == Today && e.Status != "skipped").ToList();
        var tomorrow = Today.AddDays(1);
        var occ = OccurrencesOf(c, tomorrow);
        return new Push.DailySummary(
            today.Sum(Reports.SpendOf),
            today.Count,
            occ.Count(o => o.Status == OccurrenceStatus.Unconfirmed),
            occ.Count(o => o.Status == OccurrenceStatus.Overdue),
            occ.Where(o => o.DueDate == tomorrow && !OccurrenceStatus.IsSettled(o.Status)).Select(o => o.Item.Name).ToList());
    }

    // ---------------------------------------------------------------- Reports and overview

    /// <summary>"yyyy-MM" (default: this month) to its first and last day.</summary>
    public (DateOnly From, DateOnly To) MonthRange(string? month)
    {
        DateOnly start;
        if (string.IsNullOrEmpty(month)) start = new DateOnly(Today.Year, Today.Month, 1);
        else if (!DateOnly.TryParseExact(month + "-01", "yyyy-MM-dd", out start))
            throw new BadRowException("Give the month as yyyy-MM.");
        return (start, start.AddMonths(1).AddDays(-1));
    }

    public async Task<SpendReport> SpendAsync(string? month, string? by, Guid? parentId)
    {
        await AutopostAsync();
        var (from, to) = MonthRange(month);
        var entries = await db.Transactions.AsNoTracking().Where(t => t.Date >= from && t.Date <= to).ToListAsync();
        var categories = await db.Categories.AsNoTracking().ToListAsync();
        var byTag = by == "tag";
        if (by is not (null or "category" or "tag")) throw new BadRowException("Group by 'category' or 'tag'.");
        var items = byTag ? Reports.ByTag(entries, from, to) : Reports.ByCategory(entries, categories, from, to, parentId);
        var parent = parentId is { } pid ? categories.FirstOrDefault(c => c.Id == pid) : null;
        var total = parent is null ? Reports.TotalSpend(entries, from, to) : items.Sum(i => i.AmountPaise);
        return new SpendReport(from.ToString("yyyy-MM"), byTag ? "tag" : "category", parent?.Id, parent?.Name, total, items);
    }

    public async Task<List<MonthFlow>> TrendAsync(int months, string? endMonth)
    {
        await AutopostAsync();
        var (end, _) = MonthRange(endMonth);
        return Reports.Trend(await AllEntries(), end, Math.Clamp(months, 1, 36));
    }

    public async Task<Overview> OverviewAsync(string? month)
    {
        var c = await LoadBills();
        var (from, to) = MonthRange(month);
        var accounts = c.Names.Accounts.Values.ToList();
        var balances = Ledger.Balances(accounts, c.Entries);
        var accountViews = accounts.Where(a => !a.Archived)
            .OrderBy(a => Array.IndexOf(AccountKinds.All, a.Kind)).ThenBy(a => a.SortOrder).ThenBy(a => a.Name)
            .Select(a => View(a, balances[a.Id], c.Entries, Today))
            .ToList();
        var values = await db.HoldingValues.AsNoTracking().ToListAsync();
        var holdings = c.Names.Holdings.Values.Where(h => !h.Archived).Select(h => Ledger.Summary(h, values, c.Entries)).ToList();
        return new Overview(
            Today, from.ToString("yyyy-MM"),
            Ledger.NetWorthOf(accounts, balances, holdings),
            accountViews,
            Reports.TotalSpend(c.Entries, from, to),
            Reports.TotalIncome(c.Entries, from, to),
            Reports.ByCategory(c.Entries, c.Names.Categories.Values, from, to),
            Reports.Trend(c.Entries, from, 6),
            AttentionOf(c).Select(o => View(o, c)).ToList(),
            holdings.Sum(h => h.InvestedPaise),
            holdings.Sum(h => h.GainPaise));
    }
}
