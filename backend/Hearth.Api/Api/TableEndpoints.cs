using System.Text.Json;
using Hearth.Api.Data;
using Microsoft.AspNetCore.Http.Json;
using Microsoft.EntityFrameworkCore;
using Microsoft.Extensions.Options;

namespace Hearth.Api.Api;

/// <summary>What differs between tables; everything else is shared.</summary>
public record TableSpec<T>(string Name) where T : class, IEntity, new()
{
    /// <summary>Filters rows to a date range for ?from=&amp;to=. Null: the table has no date.</summary>
    public Func<IQueryable<T>, DateOnly, DateOnly, IQueryable<T>>? Range { get; init; }

    /// <summary>Finds the existing row with the same unique key as the given one. Null: no upsert.</summary>
    public Func<IQueryable<T>, T, IQueryable<T>>? UpsertMatch { get; init; }

    /// <summary>Clean-up that the database can't do itself, run before a row is deleted.</summary>
    public Func<HearthDb, Guid, Task>? BeforeDelete { get; init; }
}

/// <summary>
/// The REST surface behind the frontend's Table&lt;T&gt; interface (frontend/src/lib/db.ts):
///   GET    /api/{table}?from=&amp;to=   list (optionally one date range)
///   POST   /api/{table}               insert an array of rows, returns them with ids
///   PATCH  /api/{table}/{id}          update only the fields sent
///   DELETE /api/{table}/{id}          delete (no error if already gone)
///   PUT    /api/{table}               upsert on the table's unique key
/// </summary>
public static class TableEndpoints
{
    public static RouteGroupBuilder MapTables(this RouteGroupBuilder api)
    {
        api.MapTable(new TableSpec<Profile>("profiles"));
        api.MapTable(new TableSpec<Recipe>("recipes")
        {
            // side_recipe_ids is a list without a foreign key, so drop the id by hand.
            BeforeDelete = async (db, id) =>
            {
                var plans = await db.MealPlans.Where(p => p.SideRecipeIds.Contains(id)).ToListAsync();
                foreach (var plan in plans) plan.SideRecipeIds = plan.SideRecipeIds.Where(x => x != id).ToList();
            },
        });
        api.MapTable(new TableSpec<DaySetting>("day_settings")
        {
            Range = (q, from, to) => q.Where(x => x.Date >= from && x.Date <= to),
            UpsertMatch = (q, r) => q.Where(x => x.Date == r.Date),
        });
        api.MapTable(new TableSpec<MealPlan>("meal_plans")
        {
            Range = (q, from, to) => q.Where(x => x.Date >= from && x.Date <= to),
            UpsertMatch = (q, r) => q.Where(x => x.Date == r.Date && x.Slot == r.Slot),
        });
        api.MapTable(new TableSpec<Activity>("activities"));
        api.MapTable(new TableSpec<ActivityLog>("activity_logs")
        {
            Range = (q, from, to) => q.Where(x => x.Date >= from && x.Date <= to),
            UpsertMatch = (q, r) => q.Where(x => x.ActivityId == r.ActivityId && x.Date == r.Date),
        });
        api.MapTable(new TableSpec<Note>("notes"));
        return api;
    }

    private static void MapTable<T>(this RouteGroupBuilder api, TableSpec<T> spec) where T : class, IEntity, new()
    {
        var group = api.MapGroup(spec.Name).AddEndpointFilter(MapErrors);

        group.MapGet("", async (HearthDb db, DateOnly? from, DateOnly? to) =>
        {
            IQueryable<T> q = db.Set<T>().AsNoTracking();
            if (from is not null || to is not null)
            {
                if (spec.Range is null) throw new BadRowException($"{spec.Name} has no date to filter by.");
                if (from is null || to is null) throw new BadRowException("Give both 'from' and 'to'.");
                q = spec.Range(q, from.Value, to.Value);
            }
            return Results.Ok(await q.OrderBy(x => x.Id).ToListAsync());
        });

        group.MapPost("", async (HearthDb db, JsonElement body, IOptions<JsonOptions> json) =>
        {
            if (body.ValueKind != JsonValueKind.Array) throw new BadRowException("Expected an array of rows.");
            var rows = body.EnumerateArray().Select(r => Create<T>(r, json.Value.SerializerOptions)).ToList();
            db.Set<T>().AddRange(rows);
            await db.SaveChangesAsync();
            return Results.Ok(rows);
        });

        group.MapPatch("{id:guid}", async (HearthDb db, Guid id, JsonElement body, IOptions<JsonOptions> json) =>
        {
            var row = await db.Set<T>().FindAsync(id);
            if (row is null) return Results.NotFound();
            RowPatcher<T>.Apply(row, body, json.Value.SerializerOptions);
            await db.SaveChangesAsync();
            return Results.NoContent();
        });

        group.MapDelete("{id:guid}", async (HearthDb db, Guid id) =>
        {
            var row = await db.Set<T>().FindAsync(id);
            if (row is null) return Results.NoContent();
            if (spec.BeforeDelete is not null) await spec.BeforeDelete(db, id);
            db.Set<T>().Remove(row);
            await db.SaveChangesAsync();
            return Results.NoContent();
        });

        if (spec.UpsertMatch is { } match)
        {
            group.MapPut("", async (HearthDb db, JsonElement body, IOptions<JsonOptions> json) =>
            {
                var options = json.Value.SerializerOptions;
                var incoming = Create<T>(body, options);
                var existing = await match(db.Set<T>(), incoming).FirstOrDefaultAsync();
                if (existing is null)
                {
                    db.Set<T>().Add(incoming);
                    existing = incoming;
                }
                else
                {
                    RowPatcher<T>.Apply(existing, body, options);
                }
                await db.SaveChangesAsync();
                return Results.Ok(existing);
            });
        }
    }

    private static T Create<T>(JsonElement body, JsonSerializerOptions options) where T : class, IEntity, new()
    {
        var row = new T { Id = Guid.CreateVersion7() };
        if (row is IHasCreatedAt dated) dated.CreatedAt = DateTimeOffset.UtcNow;
        RowPatcher<T>.Apply(row, body, options);
        return row;
    }

    /// <summary>Bad input and constraint violations become 400s instead of 500s.</summary>
    private static async ValueTask<object?> MapErrors(EndpointFilterInvocationContext ctx, EndpointFilterDelegate next)
    {
        try
        {
            return await next(ctx);
        }
        catch (BadRowException e)
        {
            return Results.Problem(e.Message, statusCode: StatusCodes.Status400BadRequest);
        }
        catch (DbUpdateException e)
        {
            return Results.Problem(e.InnerException?.Message ?? e.Message, statusCode: StatusCodes.Status400BadRequest);
        }
    }
}
