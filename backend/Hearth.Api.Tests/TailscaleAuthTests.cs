using System.Net;

namespace Hearth.Api.Tests;

public class TailscaleAuthTests(TailscaleFactory factory) : IClassFixture<TailscaleFactory>
{
    private async Task<HttpStatusCode> Get(string path, string? login)
    {
        var req = new HttpRequestMessage(HttpMethod.Get, path);
        if (login is not null) req.Headers.Add("Tailscale-User-Login", login);
        return (await factory.CreateClient().SendAsync(req)).StatusCode;
    }

    [Fact]
    public async Task Allowed_login_gets_in() =>
        Assert.Equal(HttpStatusCode.OK, await Get("/api/recipes", TailscaleFactory.Me));

    [Fact]
    public async Task Missing_header_is_401() =>
        Assert.Equal(HttpStatusCode.Unauthorized, await Get("/api/recipes", null));

    [Fact]
    public async Task Other_login_is_401() =>
        Assert.Equal(HttpStatusCode.Unauthorized, await Get("/api/recipes", "someone@example.com"));

    [Fact]
    public async Task Health_needs_no_login() =>
        Assert.Equal(HttpStatusCode.OK, await Get("/api/health", null));
}

public class MoneyAuthTests(TailscaleFactory factory) : IClassFixture<TailscaleFactory>
{
    [Theory]
    [InlineData("/api/money/overview")]
    [InlineData("/api/openapi/v1.json")]
    public async Task Money_and_openapi_need_the_login(string path)
    {
        Assert.Equal(HttpStatusCode.Unauthorized, (await factory.CreateClient().GetAsync(path)).StatusCode);
        var req = new HttpRequestMessage(HttpMethod.Get, path);
        req.Headers.Add("Tailscale-User-Login", TailscaleFactory.Me);
        Assert.Equal(HttpStatusCode.OK, (await factory.CreateClient().SendAsync(req)).StatusCode);
    }
}
