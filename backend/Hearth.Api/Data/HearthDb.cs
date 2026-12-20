using System.Text.Json;
using Microsoft.EntityFrameworkCore;

namespace Hearth.Api.Data;

/// <summary>
/// Provider-neutral model: no raw SQL beyond portable CHECK constraints, app-generated ids,
/// and primitive collections (JSON text on SQLite, native arrays on PostgreSQL).
/// </summary>
public class HearthDb(DbContextOptions<HearthDb> options) : DbContext(options)
{
    public DbSet<Profile> Profiles => Set<Profile>();
    public DbSet<Recipe> Recipes => Set<Recipe>();
    public DbSet<DaySetting> DaySettings => Set<DaySetting>();
    public DbSet<MealPlan> MealPlans => Set<MealPlan>();
    public DbSet<Activity> Activities => Set<Activity>();
    public DbSet<ActivityLog> ActivityLogs => Set<ActivityLog>();
    public DbSet<Note> Notes => Set<Note>();
    public DbSet<Account> Accounts => Set<Account>();
    public DbSet<Category> Categories => Set<Category>();
    public DbSet<Holding> Holdings => Set<Holding>();
    public DbSet<HoldingValue> HoldingValues => Set<HoldingValue>();
    public DbSet<Recurring> Recurring => Set<Recurring>();
    public DbSet<Transaction> Transactions => Set<Transaction>();
    public DbSet<PushSubscription> PushSubscriptions => Set<PushSubscription>();

    protected override void OnModelCreating(ModelBuilder b)
    {
        b.Entity<Profile>().ToTable("profiles");

        b.Entity<Recipe>().ToTable("recipes", t =>
        {
            t.HasCheckConstraint("ck_recipes_role", "role IN ('main', 'side')");
            t.HasCheckConstraint("ck_recipes_diet", "diet IN ('veg', 'egg')");
            t.HasCheckConstraint("ck_recipes_status", "status IN ('favourite', 'regular', 'want_to_try')");
        });

        b.Entity<DaySetting>(e =>
        {
            e.ToTable("day_settings");
            e.HasIndex(x => x.Date).IsUnique();
        });

        b.Entity<MealPlan>(e =>
        {
            e.ToTable("meal_plans", t => t.HasCheckConstraint("ck_meal_plans_slot", "slot IN ('lunch')"));
            e.HasIndex(x => new { x.Date, x.Slot }).IsUnique();
            e.HasOne<Recipe>().WithMany().HasForeignKey(x => x.MainRecipeId).OnDelete(DeleteBehavior.SetNull);
        });

        b.Entity<Activity>().ToTable("activities", t =>
            t.HasCheckConstraint("ck_activities_kind", "kind IN ('checkbox', 'timed')"));

        b.Entity<ActivityLog>(e =>
        {
            e.ToTable("activity_logs");
            e.HasIndex(x => new { x.ActivityId, x.Date }).IsUnique();
            e.HasOne<Activity>().WithMany().HasForeignKey(x => x.ActivityId).OnDelete(DeleteBehavior.Cascade);
        });

        b.Entity<Note>().ToTable("notes");

        ConfigureMoney(b);

        // snake_case columns, so the schema reads naturally in any SQL database.
        foreach (var entity in b.Model.GetEntityTypes())
            foreach (var property in entity.GetProperties())
                property.SetColumnName(JsonNamingPolicy.SnakeCaseLower.ConvertName(property.Name));
    }

    /// <summary>
    /// Money tables (docs/MONEY-PLAN.md). The CHECKs are the last line of defence; the API's
    /// Money/Validation.cs gives the friendly errors first. Ledger rows block deleting what they
    /// point at (Restrict), so history is never lost silently; the API archives instead.
    /// </summary>
    private static void ConfigureMoney(ModelBuilder b)
    {
        b.Entity<Account>().ToTable("accounts", t =>
        {
            t.HasCheckConstraint("ck_accounts_kind", "kind IN ('bank', 'cash', 'wallet', 'card', 'loan')");
            t.HasCheckConstraint("ck_accounts_credit_limit", "credit_limit_paise IS NULL OR credit_limit_paise >= 0");
            t.HasCheckConstraint("ck_accounts_statement_day", "statement_day IS NULL OR statement_day BETWEEN 1 AND 31");
            t.HasCheckConstraint("ck_accounts_due_day", "due_day IS NULL OR due_day BETWEEN 1 AND 31");
        });

        b.Entity<Category>(e =>
        {
            e.ToTable("categories", t => t.HasCheckConstraint("ck_categories_kind", "kind IN ('expense', 'income')"));
            e.HasOne<Category>().WithMany().HasForeignKey(x => x.ParentId).OnDelete(DeleteBehavior.Restrict);
            e.HasIndex(x => x.Key).IsUnique();
        });

        b.Entity<Holding>().ToTable("holdings", t =>
        {
            t.HasCheckConstraint("ck_holdings_kind",
                "kind IN ('mutual_fund', 'stock', 'fd', 'rd', 'ppf', 'epf', 'nps', 'gold', 'bond', 'other')");
            t.HasCheckConstraint("ck_holdings_opening_invested", "opening_invested_paise >= 0");
        });

        b.Entity<HoldingValue>(e =>
        {
            e.ToTable("holding_values", t => t.HasCheckConstraint("ck_holding_values_value", "value_paise >= 0"));
            e.HasIndex(x => new { x.HoldingId, x.Date }).IsUnique();
            e.HasOne<Holding>().WithMany().HasForeignKey(x => x.HoldingId).OnDelete(DeleteBehavior.Cascade);
        });

        b.Entity<Recurring>(e =>
        {
            e.ToTable("recurring", t =>
            {
                t.HasCheckConstraint("ck_recurring_type", "type IN ('expense', 'income', 'transfer', 'invest')");
                t.HasCheckConstraint("ck_recurring_amount", "amount_paise IS NULL OR amount_paise >= 0");
                t.HasCheckConstraint("ck_recurring_every_months", "every_months IS NULL OR every_months IN (1, 2, 3, 6, 12)");
                t.HasCheckConstraint("ck_recurring_remind_days", "remind_days BETWEEN 0 AND 30");
                t.HasCheckConstraint("ck_recurring_transfer",
                    "type <> 'transfer' OR (to_account_id IS NOT NULL AND to_account_id <> account_id)");
                t.HasCheckConstraint("ck_recurring_invest", "type <> 'invest' OR holding_id IS NOT NULL");
            });
            e.HasOne<Account>().WithMany().HasForeignKey(x => x.AccountId).OnDelete(DeleteBehavior.Restrict);
            e.HasOne<Account>().WithMany().HasForeignKey(x => x.ToAccountId).OnDelete(DeleteBehavior.Restrict);
            e.HasOne<Holding>().WithMany().HasForeignKey(x => x.HoldingId).OnDelete(DeleteBehavior.Restrict);
            e.HasOne<Category>().WithMany().HasForeignKey(x => x.CategoryId).OnDelete(DeleteBehavior.Restrict);
        });

        b.Entity<Transaction>(e =>
        {
            e.ToTable("transactions", t =>
            {
                t.HasCheckConstraint("ck_transactions_type",
                    "type IN ('expense', 'income', 'transfer', 'invest', 'redeem', 'adjustment')");
                t.HasCheckConstraint("ck_transactions_status", "status IN ('confirmed', 'unconfirmed', 'skipped')");
                t.HasCheckConstraint("ck_transactions_amount", "type = 'adjustment' OR amount_paise >= 0");
                t.HasCheckConstraint("ck_transactions_transfer",
                    "type <> 'transfer' OR (to_account_id IS NOT NULL AND to_account_id <> account_id)");
                t.HasCheckConstraint("ck_transactions_holding", "type NOT IN ('invest', 'redeem') OR holding_id IS NOT NULL");
            });
            e.HasIndex(x => x.Date);
            // One entry per occurrence of a recurring item; rows with nulls don't clash (SQLite and PostgreSQL).
            e.HasIndex(x => new { x.RecurringId, x.DueDate }).IsUnique();
            e.HasOne<Account>().WithMany().HasForeignKey(x => x.AccountId).OnDelete(DeleteBehavior.Restrict);
            e.HasOne<Account>().WithMany().HasForeignKey(x => x.ToAccountId).OnDelete(DeleteBehavior.Restrict);
            e.HasOne<Holding>().WithMany().HasForeignKey(x => x.HoldingId).OnDelete(DeleteBehavior.Restrict);
            e.HasOne<Category>().WithMany().HasForeignKey(x => x.CategoryId).OnDelete(DeleteBehavior.Restrict);
            e.HasOne<Recurring>().WithMany().HasForeignKey(x => x.RecurringId).OnDelete(DeleteBehavior.SetNull);
        });

        b.Entity<PushSubscription>(e =>
        {
            e.ToTable("push_subscriptions");
            e.HasIndex(x => x.Endpoint).IsUnique();
        });
    }
}
