using System.Security.Cryptography;
using System.Text;
using System.Text.Json.Nodes;
using Hearth.Api.Push;

namespace Hearth.Api.Tests.Money;

public class WebPushTests
{
    /// <summary>The worked example in RFC 8291, Appendix A.</summary>
    [Fact]
    public void Encrypts_the_rfc_8291_example_exactly()
    {
        var asPublic = WebPush.FromB64("BP4z9KsN6nGRTbVYI_c7VJSPQTBtkgcy27mlmlMoZIIgDll6e3vCYLocInmYWAmS6TlzAC8wEqKK6PBru3jl7A8");
        var asPrivate = WebPush.FromB64("yfWPiYE-n46HLnH0KqZOF1fJJU3MYrct3AELtAQ-oRw");
        var uaPublic = WebPush.FromB64("BCVxsr7N_eNgVRqvHtD0zTZsEc6-VV-JvLexhqUzORcxaOzi6-AYWXvTBHm4bjyPjs7Vd8pZGH6SRpkNtoIAiw4");
        var auth = WebPush.FromB64("BTBZMqHH6r4Tts7J_aSIgg");
        var salt = WebPush.FromB64("DGv6ra1nlYgDCS1FRnbzlw");

        var body = WebPush.Encrypt(Encoding.UTF8.GetBytes("When I grow up, I want to be a watermelon"), uaPublic, auth, WebPush.P256(asPublic, asPrivate), salt);

        Assert.Equal(
            "DGv6ra1nlYgDCS1FRnbzlwAAEABBBP4z9KsN6nGRTbVYI_c7VJSPQTBtkgcy27mlmlMoZIIgDll6e3vCYLocInmYWAmS6TlzAC8wEqKK6PBru3jl7A_yl95bQpu6cVPTpK4Mqgkf1CXztLVBSt2Ks3oZwbuwXPXLWyouBWLVWGNWQexSgSxsj_Qulcy4a-fN",
            WebPush.B64(body));
    }

    [Fact]
    public void Vapid_token_is_a_verifiable_es256_jwt_for_the_push_origin()
    {
        var (pub, priv) = WebPush.GenerateVapidKeys();
        var now = DateTimeOffset.Parse("2027-03-10T10:00:00Z");

        var value = WebPush.VapidAuthorization("https://fcm.googleapis.com/fcm/send/abc", "mailto:me@example.com", WebPush.FromB64(pub), WebPush.FromB64(priv), now);

        Assert.StartsWith("vapid t=", value);
        Assert.EndsWith($", k={pub}", value);
        var jwt = value["vapid t=".Length..value.IndexOf(',')].Split('.');
        var claims = JsonNode.Parse(WebPush.FromB64(jwt[1]))!;
        Assert.Equal("https://fcm.googleapis.com", claims["aud"]!.GetValue<string>());
        Assert.Equal(now.AddHours(12).ToUnixTimeSeconds(), claims["exp"]!.GetValue<long>());
        using var key = ECDsa.Create(WebPush.P256(WebPush.FromB64(pub)));
        Assert.True(key.VerifyData(Encoding.ASCII.GetBytes($"{jwt[0]}.{jwt[1]}"), WebPush.FromB64(jwt[2]), HashAlgorithmName.SHA256));
    }
}
