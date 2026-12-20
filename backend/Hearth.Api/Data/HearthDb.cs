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

        // snake_case columns, so the schema reads naturally in any SQL database.
        foreach (var entity in b.Model.GetEntityTypes())
            foreach (var property in entity.GetProperties())
                property.SetColumnName(JsonNamingPolicy.SnakeCaseLower.ConvertName(property.Name));
    }
}
