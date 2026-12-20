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
