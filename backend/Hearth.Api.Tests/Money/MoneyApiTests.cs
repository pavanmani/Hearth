using System.Net;
using System.Net.Http.Json;
using System.Text.Json.Nodes;
using Hearth.Api.Data;
using Hearth.Api.Money;
using Microsoft.EntityFrameworkCore;
using Microsoft.Extensions.DependencyInjection;

namespace Hearth.Api.Tests.Money;

/// <summary>/api/money end to end against a real SQLite file. Each test makes its own accounts; the class shares one clock.</summary>
public class MoneyApiTests : IClassFixture<MoneyFactory>
{
    private readonly MoneyFactory _factory;
    private readonly HttpClient _http;

    public MoneyApiTests(MoneyFactory factory)
    {
        _factory = factory;
        _http = factory.CreateClient();
        factory.Clock.SetDate("2027-03-10");
    }

    private static string Unique(string name) => $"{name} {Guid.NewGuid().ToString()[..6]}";

    private async Task<JsonNode> Get(string path)
    {
        var res = await _http.GetAsync($"/api/money/{path}");
        Assert.True(res.IsSuccessStatusCode, $"GET {path}: {res.StatusCode} {await res.Content.ReadAsStringAsync()}");
        return (await res.Content.ReadFromJsonAsync<JsonNode>())!;
    }

    private async Task<JsonNode> Send(HttpMethod method, string path, object? body = null)
    {
        var res = await _http.SendAsync(new HttpRequestMessage(method, $"/api/money/{path}")
        {
            Content = body is null ? null : JsonContent.Create(body),
        });
        Assert.True(res.IsSuccessStatusCode, $"{method} {path}: {res.StatusCode} {await res.Content.ReadAsStringAsync()}");
        return res.StatusCode == HttpStatusCode.NoContent ? new JsonObject() : (await res.Content.ReadFromJsonAsync<JsonNode>())!;
    }

    private Task<JsonNode> Post(string path, object? body = null) => Send(HttpMethod.Post, path, body);
    private Task<JsonNode> Put(string path, object body) => Send(HttpMethod.Put, path, body);

    private async Task<string> Rejected(HttpMethod method, string path, object? body = null)
    {
        var res = await _http.SendAsync(new HttpRequestMessage(method, $"/api/money/{path}")
        {
            Content = body is null ? null : JsonContent.Create(body),
        });
        Assert.Equal(HttpStatusCode.BadRequest, res.StatusCode);
        return (await res.Content.ReadFromJsonAsync<JsonNode>())!["detail"]!.GetValue<string>();
    }

    private static string Id(JsonNode n) => n["id"]!.GetValue<string>();
    private static long L(JsonNode? n) => n!.GetValue<long>();

    private Task<JsonNode> Account(string kind, long opening = 0, object? extra = null, string openedOn = "2027-03-01") =>
        Post("accounts", Merge(new { name = Unique(kind), kind, opening_amount_paise = opening, opening_date = openedOn }, extra));

    private static JsonObject Merge(object a, object? b)
    {
        var o = JsonSerializer(a);
        if (b is not null) foreach (var (k, v) in JsonSerializer(b)) o[k] = v?.DeepClone();
        return o;
    }

    private static JsonObject JsonSerializer(object o) => System.Text.Json.JsonSerializer.SerializeToNode(o)!.AsObject();

    private Task<JsonNode> Spend(string accountId, long amount, string? categoryId = null, string[]? tags = null, string date = "2027-03-10",
        string? payee = null) =>
        Post("transactions", new { type = "expense", amount_paise = amount, account_id = accountId, category_id = categoryId, tags, date, payee });

    private async Task<string> CategoryId(string name) =>
        Id((await Get("categories")).AsArray().SelectMany(c => c!["children"]!.AsArray().Prepend(c)).First(c => c!["name"]!.GetValue<string>() == name)!);

    [Fact]
    public async Task Starter_categories_are_seeded_once()
    {
        var tree = (await Get("categories")).AsArray();
        var food = tree.Single(c => c!["name"]!.GetValue<string>() == "Food")!;
        Assert.Equal(["Groceries", "Eating out", "Food delivery"], food["children"]!.AsArray().Select(c => c!["name"]!.GetValue<string>()));
        Assert.Contains(tree, c => c!["name"]!.GetValue<string>() == "Salary" && c["kind"]!.GetValue<string>() == "income");

        using var scope = _factory.Services.CreateScope();
        var db = scope.ServiceProvider.GetRequiredService<HearthDb>();
        var count = await db.Categories.CountAsync();
        await MoneySeeder.SeedAsync(db, TimeProvider.System);
        Assert.Equal(count, await db.Categories.CountAsync());
        Assert.Equal(1, await db.Categories.CountAsync(c => c.Key == "loan_interest"));
    }

    [Fact]
    public async Task Card_spend_then_paying_the_card_from_the_bank()
    {
        var bank = await Account("bank", 1_00_000_00);
        var card = await Account("card", 2_000_00, new { credit_limit_paise = 50_000_00, statement_day = 5, due_day = 25 });
        Assert.Equal(-2_000_00, L(card["balance_paise"]));
        Assert.Equal(2_000_00, L(card["owed_paise"]));
        Assert.Equal(2_000_00, L(card["opening_amount_paise"]));

        await Spend(Id(card), 3_000_00, date: "2027-03-04");
        await Spend(Id(card), 1_000_00, date: "2027-03-08");
        await Post("transactions", new { type = "transfer", amount_paise = 4_000_00, account_id = Id(bank), to_account_id = Id(card), date = "2027-03-09" });

        var c = await Get($"accounts/{Id(card)}");
        Assert.Equal(-2_000_00, L(c["balance_paise"]));
        var s = c["statement"]!;
        Assert.Equal("2027-03-05", s["statement_date"]!.GetValue<string>());
        Assert.Equal("2027-03-25", s["due_date"]!.GetValue<string>());
        Assert.Equal(5_000_00, L(s["statement_paise"]));
        Assert.Equal(1_000_00, L(s["amount_due_paise"]));
        Assert.Equal(48_000_00, L(s["available_paise"]));
        Assert.Equal(96_000_00, L((await Get($"accounts/{Id(bank)}"))["balance_paise"]));
    }

    [Fact]
    public async Task A_new_card_can_get_its_monthly_bill()
    {
        var bank = await Account("bank", 1_000_00);
        var card = await Account("card", 0, new { statement_day = 20, due_day = 8, create_bill_from_account_id = Id(bank) });
        var bill = (await Get("recurring")).AsArray().Single(r => r!["to_account_id"]?.GetValue<string>() == Id(card))!;
        Assert.Equal(("transfer", "2027-04-08", 1), (bill["type"]!.GetValue<string>(), bill["first_due"]!.GetValue<string>(), bill["every_months"]!.GetValue<int>()));
        Assert.Null(bill["amount_paise"]);
        Assert.Contains("card with a due day", await Rejected(HttpMethod.Post, "accounts",
            new { name = "x", kind = "bank", create_bill_from_account_id = Id(bank) }));
    }

    [Fact]
    public async Task Entry_rules_give_friendly_400s()
    {
        var bank = await Account("bank", 1_000_00);
        var salary = await CategoryId("Salary");
        Assert.Contains("above zero", await Rejected(HttpMethod.Post, "transactions", new { type = "expense", amount_paise = 0, account_id = Id(bank) }));
        Assert.Contains("spending category", await Rejected(HttpMethod.Post, "transactions",
            new { type = "expense", amount_paise = 100, account_id = Id(bank), category_id = salary }));
        Assert.Contains("two different", await Rejected(HttpMethod.Post, "transactions",
            new { type = "transfer", amount_paise = 100, account_id = Id(bank), to_account_id = Id(bank) }));
        Assert.Contains("reconciling", await Rejected(HttpMethod.Post, "transactions", new { type = "adjustment", amount_paise = 100, account_id = Id(bank) }));
        Assert.Contains("opening balance", await Rejected(HttpMethod.Post, "transactions",
            new { type = "expense", amount_paise = 100, account_id = Id(bank), date = "2027-02-01" }));
        Assert.Contains("Last 4", await Rejected(HttpMethod.Post, "accounts", new { name = "X", kind = "bank", last4 = "4111111111111111" }));

        await Send(HttpMethod.Delete, $"accounts/{Id(bank)}"); // unused: deleted
        var gone = await _http.GetAsync($"/api/money/accounts/{Id(bank)}");
        Assert.Equal(HttpStatusCode.NotFound, gone.StatusCode);
    }

    [Fact]
    public async Task Deleting_things_in_use_archives_them()
    {
        var bank = await Account("bank", 1_000_00);
        var cat = await Post("categories", new { name = Unique("Pets"), kind = "expense" });
        await Spend(Id(bank), 100_00, Id(cat));

        var acc = await Send(HttpMethod.Delete, $"accounts/{Id(bank)}");
        Assert.True(acc["archived"]!.GetValue<bool>());
        Assert.True((await Send(HttpMethod.Delete, $"categories/{Id(cat)}"))["archived"]!.GetValue<bool>());
        Assert.Contains("archived", await Rejected(HttpMethod.Post, "transactions",
            new { type = "expense", amount_paise = 100, account_id = Id(bank) }));
    }

    [Fact]
    public async Task Categories_one_level_deep_and_same_kind()
    {
        var parent = await Post("categories", new { name = Unique("Hobbies"), kind = "expense" });
        var child = await Post("categories", new { name = "Guitar", parent_id = Id(parent) });
        Assert.Equal("expense", child["kind"]!.GetValue<string>());
        Assert.Contains("one level", await Rejected(HttpMethod.Post, "categories", new { name = "Strings", parent_id = Id(child) }));
        Assert.Contains("same kind", await Rejected(HttpMethod.Post, "categories", new { name = "Gigs", kind = "income", parent_id = Id(parent) }));
    }

    [Fact]
    public async Task Reconciling_a_bank_and_a_loan()
    {
        var bank = await Account("bank", 10_000_00);
        var r = await Post($"accounts/{Id(bank)}/reconcile", new { actual_paise = 9_500_00 });
        Assert.Equal(9_500_00, L(r["account"]!["balance_paise"]));
        Assert.Equal(-500_00, L(r["adjustment"]!["amount_paise"]));
        Assert.Null(r["adjustment"]!["category_id"]);

        var loan = await Account("loan", 5_00_000_00);
        await Post("transactions", new { type = "transfer", amount_paise = 20_000_00, account_id = Id(bank), to_account_id = Id(loan) });
        var l = await Post($"accounts/{Id(loan)}/reconcile", new { actual_paise = 4_83_000_00 });
        Assert.Equal(4_83_000_00, L(l["account"]!["owed_paise"]));
        Assert.Equal("Loan interest", l["adjustment"]!["category_name"]!.GetValue<string>());
        Assert.Contains("positive", await Rejected(HttpMethod.Post, $"accounts/{Id(loan)}/reconcile", new { actual_paise = -4_83_000_00 }));

        var fees = (await Get("reports/spend?month=2027-03")).AsObject()["items"]!.AsArray().Single(i => i!["name"]!.GetValue<string>() == "Fees")!;
        Assert.True(L(fees["amount_paise"]) >= 3_000_00);
        Assert.Null((await Post($"accounts/{Id(bank)}/reconcile", new { actual_paise = -10_500_00 }))["adjustment"]);
    }

    [Fact]
    public async Task Bills_pay_undo_pay_skip_and_overdue()
    {
        var bank = await Account("bank", 1_00_000_00);
        var rent = await Post("recurring", new
        {
            name = Unique("Rent"), type = "expense", amount_paise = 20_000_00, account_id = Id(bank),
            category_id = await CategoryId("Rent"), first_due = "2027-03-12", every_months = 1,
        });
        var rid = Id(rent["item"]!);
        Assert.Equal("2027-03-12", rent["item"]!["next_due"]!.GetValue<string>());
        Assert.Equal("due", rent["item"]!["next_status"]!.GetValue<string>());
        Assert.Contains("recur=RRULE%3AFREQ%3DMONTHLY", rent["calendar_url"]!.GetValue<string>());

        var bills = await Get("bills");
        Assert.Contains(bills["this_week"]!.AsArray(), o => o!["recurring_id"]!.GetValue<string>() == rid);
        Assert.Contains((await Get("attention")).AsArray(), o => o!["recurring_id"]!.GetValue<string>() == rid);

        var paid = await Post($"bills/{rid}/2027-03-12/pay");
        Assert.Equal((20_000_00L, "confirmed", "Rent", "Home"),
            (L(paid["amount_paise"]), paid["status"]!.GetValue<string>(), paid["category_name"]!.GetValue<string>(), paid["parent_category_name"]!.GetValue<string>()));
        Assert.Contains("already", await Rejected(HttpMethod.Post, $"bills/{rid}/2027-03-12/pay"));
        Assert.Contains("isn't due", await Rejected(HttpMethod.Post, $"bills/{rid}/2027-03-13/pay"));
        Assert.Equal(80_000_00, L((await Get($"accounts/{Id(bank)}"))["balance_paise"]));

        await Send(HttpMethod.Delete, $"bills/{rid}/2027-03-12");
        Assert.Equal(1_00_000_00, L((await Get($"accounts/{Id(bank)}"))["balance_paise"]));
        await Post($"bills/{rid}/2027-03-12/pay", new { amount_paise = 19_000_00, date = "2027-03-11" });
        Assert.Equal(81_000_00, L((await Get($"accounts/{Id(bank)}"))["balance_paise"]));

        await Post($"bills/{rid}/2027-04-12/skip");
        _factory.Clock.SetDate("2027-05-20");
        bills = await Get("bills");
        Assert.Equal(["2027-05-12"], bills["overdue"]!.AsArray().Where(o => o!["recurring_id"]!.GetValue<string>() == rid)
            .Select(o => o!["due_date"]!.GetValue<string>()));
        Assert.Equal(81_000_00, L((await Get($"accounts/{Id(bank)}"))["balance_paise"])); // the skip moved no money
    }

    [Fact]
    public async Task Autopay_posts_once_as_unconfirmed_then_confirms()
    {
        var bank = await Account("bank", 0);
        var salary = await Post("recurring", new
        {
            name = Unique("Salary"), type = "income", amount_paise = 90_000_00, account_id = Id(bank),
            category_id = await CategoryId("Salary"), first_due = "2027-03-15", every_months = 1, autopay = true,
        });
        var rid = Id(salary["item"]!);

        _factory.Clock.SetDate("2027-03-16");
        Assert.Equal(90_000_00, L((await Get($"accounts/{Id(bank)}"))["balance_paise"]));
        using (var scope = _factory.Services.CreateScope())
        {
            var service = scope.ServiceProvider.GetRequiredService<MoneyService>();
            Assert.Equal(0, await service.AutopostAsync());
            Assert.Equal(1, await scope.ServiceProvider.GetRequiredService<HearthDb>().Transactions.CountAsync(t => t.RecurringId == Guid.Parse(rid)));
        }
        var bills = await Get("bills");
        Assert.Contains(bills["unconfirmed"]!.AsArray(), o => o!["recurring_id"]!.GetValue<string>() == rid);
        Assert.DoesNotContain((await Get("attention")).AsArray(), o => o!["recurring_id"]!.GetValue<string>() == rid);

        _factory.Clock.SetDate("2027-03-19");
        Assert.Contains((await Get("attention")).AsArray(), o => o!["recurring_id"]!.GetValue<string>() == rid && o["status"]!.GetValue<string>() == "unconfirmed");

        var confirmed = await Post($"bills/{rid}/2027-03-15/confirm", new { amount_paise = 91_000_00 });
        Assert.Equal(("confirmed", 91_000_00L), (confirmed["status"]!.GetValue<string>(), L(confirmed["amount_paise"])));
        Assert.Equal(91_000_00, L((await Get($"accounts/{Id(bank)}"))["balance_paise"]));
    }

    [Fact]
    public async Task Card_bill_with_varying_amount_defaults_to_the_statement()
    {
        var bank = await Account("bank", 1_00_000_00);
        var card = await Account("card", 0, new { statement_day = 5, due_day = 25 });
        await Spend(Id(card), 7_500_00, date: "2027-03-03");
        var bill = await Post("recurring", new
        {
            name = Unique("Card bill"), type = "transfer", account_id = Id(bank), to_account_id = Id(card), first_due = "2027-03-25", every_months = 1,
        });
        var rid = Id(bill["item"]!);
        var occurrence = (await Get("bills"))["later_this_month"]!.AsArray().Single(o => o!["recurring_id"]!.GetValue<string>() == rid)!;
        Assert.True(occurrence["varies"]!.GetValue<bool>());
        Assert.Equal(7_500_00, L(occurrence["suggested_amount_paise"]));

        var paid = await Post($"bills/{rid}/2027-03-25/pay");
        Assert.Equal(7_500_00, L(paid["amount_paise"]));
        Assert.Equal(0, L((await Get($"accounts/{Id(card)}"))["owed_paise"]));
    }

    [Fact]
    public async Task Deleting_a_recurring_item_keeps_its_payments()
    {
        var bank = await Account("bank", 10_000_00);
        var phone = await Post("recurring", new { name = Unique("Phone"), amount_paise = 499_00, account_id = Id(bank), first_due = "2027-03-10", every_months = 1 });
        var rid = Id(phone["item"]!);
        var paid = await Post($"bills/{rid}/2027-03-10/pay");
        await Send(HttpMethod.Delete, $"recurring/{rid}");

        var entry = await Get($"transactions/{Id(paid)}");
        Assert.Null(entry["recurring_id"]);
        Assert.Equal(9_501_00, L((await Get($"accounts/{Id(bank)}"))["balance_paise"]));
    }

    [Fact]
    public async Task Holdings_sip_value_and_archive()
    {
        var bank = await Account("bank", 1_00_000_00);
        var fund = await Post("holdings", new { name = Unique("Flexi cap"), kind = "mutual_fund", opening_invested_paise = 1_00_000_00 });
        var hid = Id(fund["holding"]!);
        await Put($"holdings/{hid}/value", new { value_paise = 1_20_000_00, date = "2027-03-01" });
        await Post("transactions", new { type = "invest", amount_paise = 10_000_00, account_id = Id(bank), holding_id = hid, date = "2027-03-05" });

        var h = (await Get($"holdings/{hid}"))["holding"]!["summary"]!;
        Assert.Equal((1_10_000_00L, 1_30_000_00L, true, 20_000_00L),
            (L(h["invested_paise"]), L(h["value_paise"]), h["estimated"]!.GetValue<bool>(), L(h["gain_paise"])));
        Assert.Equal(90_000_00, L((await Get($"accounts/{Id(bank)}"))["balance_paise"]));
        Assert.Contains("future", await Rejected(HttpMethod.Put, $"holdings/{hid}/value", new { value_paise = 1, date = "2027-12-01" }));

        Assert.True((await Send(HttpMethod.Delete, $"holdings/{hid}"))["archived"]!.GetValue<bool>());
        var unused = await Post("holdings", new { name = Unique("FD"), kind = "fd" });
        Assert.True((await Send(HttpMethod.Delete, $"holdings/{Id(unused["holding"]!)}"))["deleted"]!.GetValue<bool>());
    }

    [Fact]
    public async Task Activity_filters_pages_and_reports()
    {
        var bank = await Account("bank", 50_000_00);
        var groceries = await CategoryId("Groceries");
        var tag = Unique("trip").Replace(" ", "-").ToLowerInvariant();
        await Spend(Id(bank), 1_200_00, groceries, [tag, "Home"], "2027-03-02", "Ratnadeep");
        await Spend(Id(bank), 300_00, await CategoryId("Eating out"), [$"#{tag.ToUpperInvariant()}"], "2027-03-03");
        await Spend(Id(bank), 900_00, null, null, "2027-03-04");

        var mine = await Get($"transactions?account_id={Id(bank)}&limit=2");
        Assert.Equal(3, mine["total"]!.GetValue<int>());
        Assert.Equal(2, mine["next_cursor"]!.GetValue<int>());
        Assert.Equal("2027-03-04", mine["days"]![0]!["date"]!.GetValue<string>());
        Assert.Equal(2_400_00, L(mine["spend_paise"]));

        var food = await Get($"transactions?account_id={Id(bank)}&category_id={await CategoryId("Food")}");
        Assert.Equal(2, food["total"]!.GetValue<int>());
        Assert.Equal(2, (await Get($"transactions?tag=%23{tag}"))["total"]!.GetValue<int>());
        Assert.Equal(1, (await Get($"transactions?account_id={Id(bank)}&q=ratna"))["total"]!.GetValue<int>());

        var byTag = await Get("reports/spend?month=2027-03&by=tag");
        Assert.Equal(1_500_00, L(byTag["items"]!.AsArray().Single(i => i!["key"]!.GetValue<string>() == tag)!["amount_paise"]));
        var drill = await Get($"reports/spend?month=2027-03&parent_id={await CategoryId("Food")}");
        Assert.Equal("Food", drill["parent_name"]!.GetValue<string>());
        Assert.Contains((await Get("tags")).AsArray(), t => t!["tag"]!.GetValue<string>() == tag && t["count"]!.GetValue<int>() == 2);

        var overview = await Get("overview?month=2027-03");
        Assert.Equal(6, overview["trend"]!.AsArray().Count);
        Assert.True(L(overview["spend_paise"]) >= 2_400_00);
        Assert.NotNull(overview["net_worth"]!["total_paise"]);
    }

    [Fact]
    public async Task Openapi_document_lists_the_money_routes()
    {
        var doc = await _http.GetFromJsonAsync<JsonNode>("/api/openapi/v1.json");
        Assert.NotNull(doc!["paths"]!["/api/money/overview"]);
    }
}
