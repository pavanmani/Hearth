using System.Net;
using System.Net.Http.Json;
using System.Text.Json.Nodes;

namespace Hearth.Api.Tests;

public class TableApiTests : IClassFixture<HearthFactory>
{
    private readonly HttpClient _http;

    public TableApiTests(HearthFactory factory) => _http = factory.CreateClient();

    private async Task<JsonArray> List(string path) =>
        (await _http.GetFromJsonAsync<JsonArray>(path))!;

    private async Task<JsonArray> Insert(string table, params object[] rows)
    {
        var res = await _http.PostAsJsonAsync($"/api/{table}", rows);
        Assert.Equal(HttpStatusCode.OK, res.StatusCode);
        return (await res.Content.ReadFromJsonAsync<JsonArray>())!;
    }

    private async Task<JsonObject> Upsert(string table, object row)
    {
        var res = await _http.PutAsJsonAsync($"/api/{table}", row);
        Assert.Equal(HttpStatusCode.OK, res.StatusCode);
        return (await res.Content.ReadFromJsonAsync<JsonObject>())!;
    }

    private static string Id(JsonNode? row) => row!["id"]!.GetValue<string>();

    [Fact]
    public async Task Insert_fills_id_created_at_and_defaults_in_snake_case()
    {
        var rows = await Insert("recipes", new { name = "Tomato pappu", category = "pappu", protein_g = 9 });

        var r = rows.Single()!;
        Assert.True(Guid.TryParse(Id(r), out _));
        Assert.NotNull(r["created_at"]);
        Assert.Equal("main", r["role"]!.GetValue<string>());
        Assert.Equal("regular", r["status"]!.GetValue<string>());
        Assert.Null(r["source_url"]);
        Assert.Contains(await List("/api/recipes"), x => Id(x) == Id(r));
    }

    [Fact]
    public async Task Patch_changes_only_the_fields_sent()
    {
        var id = Id((await Insert("activities", new { name = "Gym", weekdays = new[] { 1, 3 }, sort_order = 4 }))[0]);

        var res = await _http.PatchAsJsonAsync($"/api/activities/{id}", new { name = "Run" });

        Assert.Equal(HttpStatusCode.NoContent, res.StatusCode);
        var row = (await List("/api/activities")).Single(x => Id(x) == id)!;
        Assert.Equal("Run", row["name"]!.GetValue<string>());
        Assert.Equal(4, row["sort_order"]!.GetValue<int>());
        Assert.Equal([1, 3], row["weekdays"]!.AsArray().Select(x => x!.GetValue<int>()));
    }

    [Theory]
    [InlineData("""{ "nope": 1 }""")]
    [InlineData("""{ "id": "00000000-0000-0000-0000-000000000000" }""")]
    [InlineData("""{ "name": null }""")]
    [InlineData("""{ "protein_g": "lots" }""")]
    [InlineData("""{ "role": "dessert" }""")]
    public async Task Bad_patches_are_400s(string body)
    {
        var id = Id((await Insert("recipes", new { name = "Dal" }))[0]);

        var res = await _http.PatchAsync($"/api/recipes/{id}", new StringContent(body, System.Text.Encoding.UTF8, "application/json"));

        Assert.Equal(HttpStatusCode.BadRequest, res.StatusCode);
    }

    [Fact]
    public async Task Patch_of_a_missing_row_is_404_and_delete_is_idempotent()
    {
        var missing = Guid.NewGuid();
        Assert.Equal(HttpStatusCode.NotFound, (await _http.PatchAsJsonAsync($"/api/notes/{missing}", new { done = true })).StatusCode);
        Assert.Equal(HttpStatusCode.NoContent, (await _http.DeleteAsync($"/api/notes/{missing}")).StatusCode);
    }

    [Fact]
    public async Task Upsert_inserts_then_updates_the_row_with_the_same_key()
    {
        var first = await Upsert("day_settings", new { date = "2030-01-05", is_egg_day = true });
        var second = await Upsert("day_settings", new { date = "2030-01-05", is_egg_day = false });

        Assert.Equal(Id(first), Id(second));
        var day = (await List("/api/day_settings?from=2030-01-05&to=2030-01-05")).Single()!;
        Assert.False(day["is_egg_day"]!.GetValue<bool>());
    }

    [Fact]
    public async Task Activity_log_upsert_is_keyed_on_activity_and_date()
    {
        var gym = Id((await Insert("activities", new { name = "Gym" }))[0]);
        var study = Id((await Insert("activities", new { name = "Study", kind = "timed" }))[0]);

        await Upsert("activity_logs", new { activity_id = gym, date = "2030-02-01", done = true });
        await Upsert("activity_logs", new { activity_id = study, date = "2030-02-01", minutes = 30 });
        await Upsert("activity_logs", new { activity_id = study, date = "2030-02-01", minutes = 45 });

        var logs = await List("/api/activity_logs?from=2030-02-01&to=2030-02-01");
        Assert.Equal(2, logs.Count);
        Assert.Equal(45, logs.Single(l => l!["activity_id"]!.GetValue<string>() == study)!["minutes"]!.GetValue<int>());
    }

    [Fact]
    public async Task Range_filters_dated_tables_and_is_rejected_elsewhere()
    {
        await Upsert("meal_plans", new { date = "2031-03-01", slot = "lunch" });
        await Upsert("meal_plans", new { date = "2031-03-10", slot = "lunch" });

        var inRange = await List("/api/meal_plans?from=2031-03-01&to=2031-03-05");

        Assert.Equal(["2031-03-01"], inRange.Select(p => p!["date"]!.GetValue<string>()));
        Assert.Equal(HttpStatusCode.BadRequest, (await _http.GetAsync("/api/recipes?from=2031-03-01&to=2031-03-05")).StatusCode);
        Assert.Equal(HttpStatusCode.BadRequest, (await _http.GetAsync("/api/meal_plans?from=2031-03-01")).StatusCode);
    }

    [Fact]
    public async Task Deleting_an_activity_deletes_its_logs()
    {
        var gym = Id((await Insert("activities", new { name = "Gym" }))[0]);
        await Upsert("activity_logs", new { activity_id = gym, date = "2032-01-01", done = true });

        await _http.DeleteAsync($"/api/activities/{gym}");

        Assert.Empty(await List("/api/activity_logs?from=2032-01-01&to=2032-01-01"));
    }

    [Fact]
    public async Task Deleting_a_recipe_clears_it_from_meal_plans()
    {
        var recipes = await Insert("recipes", new { name = "Pappu" }, new { name = "Fry", role = "side" }, new { name = "Raita", role = "side" });
        var (main, fry, raita) = (Id(recipes[0]), Id(recipes[1]), Id(recipes[2]));
        await Upsert("meal_plans", new { date = "2033-01-01", slot = "lunch", main_recipe_id = main, side_recipe_ids = new[] { fry, raita } });

        await _http.DeleteAsync($"/api/recipes/{main}");
        await _http.DeleteAsync($"/api/recipes/{fry}");

        var plan = (await List("/api/meal_plans?from=2033-01-01&to=2033-01-01")).Single()!;
        Assert.Null(plan["main_recipe_id"]);
        Assert.Equal([raita], plan["side_recipe_ids"]!.AsArray().Select(x => x!.GetValue<string>()));
    }

    [Fact]
    public async Task Note_times_use_hours_and_minutes()
    {
        var note = (await Insert("notes", new { title = "Call", due_date = "2034-05-06", due_time = "14:30" }))[0]!;

        Assert.Equal("14:30", note["due_time"]!.GetValue<string>());
        Assert.Equal("2034-05-06", note["due_date"]!.GetValue<string>());
    }

    [Fact]
    public async Task Unknown_api_paths_are_404()
    {
        Assert.Equal(HttpStatusCode.NotFound, (await _http.GetAsync("/api/nope")).StatusCode);
    }
}
