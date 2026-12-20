using System.Security.Claims;
using System.Text.Encodings.Web;
using Microsoft.AspNetCore.Authentication;
using Microsoft.Extensions.Options;

namespace Hearth.Api.Auth;

public class TailscaleAuthOptions : AuthenticationSchemeOptions
{
    /// <summary>Tailscale logins (e.g. you@github) allowed to use the API.</summary>
    public string[] AllowedLogins { get; set; } = [];
}

/// <summary>
/// Trusts the identity header that `tailscale serve` adds to proxied requests. This is only safe
/// because Kestrel listens on 127.0.0.1: every request has come through `tailscale serve`, which
/// strips any Tailscale-User-* headers a client sends and sets its own.
/// </summary>
public class TailscaleAuthHandler(IOptionsMonitor<TailscaleAuthOptions> options, ILoggerFactory logger, UrlEncoder encoder)
    : AuthenticationHandler<TailscaleAuthOptions>(options, logger, encoder)
{
    public const string SchemeName = "Tailscale";
    public const string LoginHeader = "Tailscale-User-Login";

    protected override Task<AuthenticateResult> HandleAuthenticateAsync()
    {
        var login = Request.Headers[LoginHeader].ToString();
        if (string.IsNullOrEmpty(login)) return Task.FromResult(AuthenticateResult.NoResult());
        if (!Options.AllowedLogins.Contains(login, StringComparer.OrdinalIgnoreCase))
            return Task.FromResult(AuthenticateResult.Fail($"Tailscale login '{login}' is not allowed."));

        var identity = new ClaimsIdentity([new Claim(ClaimTypes.Name, login)], SchemeName);
        return Task.FromResult(AuthenticateResult.Success(new AuthenticationTicket(new ClaimsPrincipal(identity), SchemeName)));
    }
}
