using Hearth.Api.Money;
using Microsoft.EntityFrameworkCore;

namespace Hearth.Api.Api;

/// <summary>
/// /api/money: domain routes for the Money module (docs/MONEY-PLAN.md). Unlike the generic table
/// routes, every write goes through MoneyService's rules, and reads return computed views.
/// Bad input is a 400 problem, a missing row a 404.
/// </summary>
public static class MoneyEndpoints
{
    public static RouteGroupBuilder MapMoney(this RouteGroupBuilder api)
    {
        var m = api.MapGroup("money").AddEndpointFilter(MapErrors).WithTags("Money");

        m.MapGet("overview", (MoneyService s, string? month) => s.OverviewAsync(month));
        m.MapGet("attention", (MoneyService s) => s.AttentionAsync());

        m.MapGet("accounts", (MoneyService s) => s.AccountsAsync());
        m.MapGet("accounts/{id:guid}", (MoneyService s, Guid id) => s.AccountAsync(id));
        m.MapPost("accounts", (MoneyService s, AccountInput body) => s.CreateAccountAsync(body));
        m.MapPut("accounts/{id:guid}", (MoneyService s, Guid id, AccountInput body) => s.UpdateAccountAsync(id, body));
        m.MapDelete("accounts/{id:guid}", (MoneyService s, Guid id) => s.DeleteAccountAsync(id));
        m.MapPost("accounts/{id:guid}/reconcile", (MoneyService s, Guid id, ReconcileInput body) => s.ReconcileAsync(id, body));

        m.MapGet("categories", (MoneyService s) => s.CategoriesAsync());
        m.MapPost("categories", (MoneyService s, CategoryInput body) => s.CreateCategoryAsync(body));
        m.MapPut("categories/{id:guid}", (MoneyService s, Guid id, CategoryInput body) => s.UpdateCategoryAsync(id, body));
        m.MapDelete("categories/{id:guid}", (MoneyService s, Guid id) => s.DeleteCategoryAsync(id));

        m.MapGet("transactions", (MoneyService s, string? month, Guid? account_id, Guid? category_id, string? tag, string? type,
                string? q, string? status, int? cursor, int? limit) =>
            s.EntriesAsync(new MoneyService.EntryQuery(month, account_id, category_id, tag, type, q, status, cursor ?? 0, limit ?? 50)));
        m.MapGet("transactions/{id:guid}", (MoneyService s, Guid id) => s.EntryAsync(id));
        m.MapPost("transactions", (MoneyService s, EntryInput body) => s.CreateEntryAsync(body));
        m.MapPut("transactions/{id:guid}", (MoneyService s, Guid id, EntryInput body) => s.UpdateEntryAsync(id, body));
        m.MapDelete("transactions/{id:guid}", async (MoneyService s, Guid id) =>
        {
            await s.DeleteEntryAsync(id);
            return Results.NoContent();
        });
        m.MapGet("tags", (MoneyService s) => s.TagsAsync());

        m.MapGet("recurring", (MoneyService s) => s.RecurringListAsync());
        m.MapGet("recurring/{id:guid}", (MoneyService s, Guid id) => s.RecurringAsync(id));
        m.MapPost("recurring", (MoneyService s, RecurringInput body) => s.CreateRecurringAsync(body));
        m.MapPut("recurring/{id:guid}", (MoneyService s, Guid id, RecurringInput body) => s.UpdateRecurringAsync(id, body));
        m.MapDelete("recurring/{id:guid}", async (MoneyService s, Guid id) =>
        {
            await s.DeleteRecurringAsync(id);
            return Results.NoContent();
        });

        m.MapGet("bills", (MoneyService s) => s.BillsAsync());
        var occurrence = m.MapGroup("bills/{recurringId:guid}/{due}");
        // The body is optional ("pay the expected amount today"), so it's read by hand: a declared
        // body would make the route need a JSON content type and miss bodiless requests.
        occurrence.MapPost("pay", async (MoneyService s, Guid recurringId, DateOnly due, HttpRequest req) =>
            await s.PayAsync(recurringId, due, await OptionalBody<PayInput>(req) ?? new PayInput()));
        occurrence.MapPost("confirm", async (MoneyService s, Guid recurringId, DateOnly due, HttpRequest req) =>
            await s.ConfirmAsync(recurringId, due, await OptionalBody<PayInput>(req) ?? new PayInput()));
        occurrence.MapPost("skip", async (MoneyService s, Guid recurringId, DateOnly due) =>
        {
            await s.SkipAsync(recurringId, due);
            return Results.NoContent();
        });
        occurrence.MapDelete("", async (MoneyService s, Guid recurringId, DateOnly due) =>
        {
            await s.UndoAsync(recurringId, due);
            return Results.NoContent();
        });

        m.MapGet("holdings", (MoneyService s) => s.HoldingsAsync());
        m.MapGet("holdings/{id:guid}", (MoneyService s, Guid id) => s.HoldingAsync(id));
        m.MapPost("holdings", (MoneyService s, HoldingInput body) => s.CreateHoldingAsync(body));
        m.MapPut("holdings/{id:guid}", (MoneyService s, Guid id, HoldingInput body) => s.UpdateHoldingAsync(id, body));
        m.MapDelete("holdings/{id:guid}", (MoneyService s, Guid id) => s.DeleteHoldingAsync(id));
        m.MapPut("holdings/{id:guid}/value", (MoneyService s, Guid id, ValueInput body) => s.SetValueAsync(id, body));

        m.MapGet("reports/spend", (MoneyService s, string? month, string? by, Guid? parent_id) => s.SpendAsync(month, by, parent_id));
        m.MapGet("reports/trend", (MoneyService s, int? months, string? end) => s.TrendAsync(months ?? 6, end));

        return api;
    }

    private static async Task<T?> OptionalBody<T>(HttpRequest req) where T : class
    {
        if (req.ContentLength is 0 || !req.HasJsonContentType()) return null;
        try
        {
            return await req.ReadFromJsonAsync<T>();
        }
        catch (System.Text.Json.JsonException)
        {
            throw new BadRowException("The request body isn't valid JSON for this route.");
        }
    }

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
        catch (NotFoundException e)
        {
            return Results.Problem(e.Message, statusCode: StatusCodes.Status404NotFound);
        }
        catch (DbUpdateException e)
        {
            return Results.Problem(e.InnerException?.Message ?? e.Message, statusCode: StatusCodes.Status400BadRequest);
        }
    }
}
