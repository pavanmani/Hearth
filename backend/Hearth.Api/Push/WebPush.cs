using System.Buffers.Binary;
using System.Security.Cryptography;
using System.Text;
using System.Text.Json;

namespace Hearth.Api.Push;

/// <summary>
/// Web Push without a third-party library: message encryption (RFC 8291, "aes128gcm" content
/// coding from RFC 8188) and VAPID sender identification (RFC 8292), on .NET's own crypto.
/// Tested against the worked example in RFC 8291 Appendix A.
/// </summary>
public static class WebPush
{
    private const int RecordSize = 4096;

    public static string B64(ReadOnlySpan<byte> bytes) => Convert.ToBase64String(bytes).TrimEnd('=').Replace('+', '-').Replace('/', '_');

    public static byte[] FromB64(string s)
    {
        var t = s.Trim().Replace('-', '+').Replace('_', '/');
        return Convert.FromBase64String(t.PadRight(t.Length + (4 - t.Length % 4) % 4, '='));
    }

    /// <summary>An uncompressed P-256 point (0x04 ‖ X ‖ Y) as EC parameters, optionally with the private scalar.</summary>
    public static ECParameters P256(byte[] publicPoint, byte[]? privateKey = null)
    {
        if (publicPoint.Length != 65 || publicPoint[0] != 0x04) throw new ArgumentException("Expected an uncompressed P-256 public key.");
        return new ECParameters
        {
            Curve = ECCurve.NamedCurves.nistP256,
            Q = new ECPoint { X = publicPoint[1..33], Y = publicPoint[33..] },
            D = privateKey,
        };
    }

    public static byte[] PublicPoint(ECParameters p) => [0x04, .. p.Q.X!, .. p.Q.Y!];

    /// <summary>
    /// Encrypts a payload for one subscription (the browser's p256dh key and auth secret). The
    /// server key pair and salt are random per message; tests pass fixed ones.
    /// </summary>
    public static byte[] Encrypt(byte[] plaintext, byte[] uaPublic, byte[] authSecret, ECParameters? serverKey = null, byte[]? salt = null)
    {
        using var server = serverKey is { } k ? ECDiffieHellman.Create(k) : ECDiffieHellman.Create(ECCurve.NamedCurves.nistP256);
        using var browser = ECDiffieHellman.Create(P256(uaPublic));
        var asPublic = PublicPoint(server.ExportParameters(false));
        salt ??= RandomNumberGenerator.GetBytes(16);

        var ecdhSecret = server.DeriveRawSecretAgreement(browser.PublicKey);
        byte[] keyInfo = [.. "WebPush: info\0"u8, .. uaPublic, .. asPublic];
        var ikm = HKDF.DeriveKey(HashAlgorithmName.SHA256, ecdhSecret, 32, authSecret, keyInfo);
        var prk = HKDF.Extract(HashAlgorithmName.SHA256, ikm, salt);
        var cek = HKDF.Expand(HashAlgorithmName.SHA256, prk, 16, "Content-Encoding: aes128gcm\0"u8.ToArray());
        var nonce = HKDF.Expand(HashAlgorithmName.SHA256, prk, 12, "Content-Encoding: nonce\0"u8.ToArray());

        // One record: the payload, then the 0x02 "last record" delimiter (no extra padding).
        byte[] padded = [.. plaintext, 0x02];
        if (padded.Length + 16 > RecordSize) throw new ArgumentException("Payload too large for one Web Push record.");
        var cipher = new byte[padded.Length];
        var tag = new byte[16];
        using (var aes = new AesGcm(cek, 16)) aes.Encrypt(nonce, padded, cipher, tag);

        var header = new byte[16 + 4 + 1 + asPublic.Length];
        salt.CopyTo(header, 0);
        BinaryPrimitives.WriteUInt32BigEndian(header.AsSpan(16), RecordSize);
        header[20] = (byte)asPublic.Length;
        asPublic.CopyTo(header, 21);
        return [.. header, .. cipher, .. tag];
    }

    /// <summary>The VAPID Authorization header value for a push service origin (RFC 8292).</summary>
    public static string VapidAuthorization(string endpoint, string subject, byte[] vapidPublic, byte[] vapidPrivate, DateTimeOffset now)
    {
        var audience = new Uri(endpoint).GetLeftPart(UriPartial.Authority);
        var header = B64(JsonSerializer.SerializeToUtf8Bytes(new { typ = "JWT", alg = "ES256" }));
        var claims = B64(JsonSerializer.SerializeToUtf8Bytes(new { aud = audience, exp = now.AddHours(12).ToUnixTimeSeconds(), sub = subject }));
        using var key = ECDsa.Create(P256(vapidPublic, vapidPrivate));
        // .NET signs ECDSA in the IEEE P1363 (r ‖ s) form that JWS ES256 uses.
        var signature = key.SignData(Encoding.ASCII.GetBytes($"{header}.{claims}"), HashAlgorithmName.SHA256);
        return $"vapid t={header}.{claims}.{B64(signature)}, k={B64(vapidPublic)}";
    }

    /// <summary>A new VAPID key pair: (public, private), base64url, for .env.</summary>
    public static (string Public, string Private) GenerateVapidKeys()
    {
        using var key = ECDsa.Create(ECCurve.NamedCurves.nistP256);
        var p = key.ExportParameters(true);
        return (B64(PublicPoint(p)), B64(p.D));
    }
}
