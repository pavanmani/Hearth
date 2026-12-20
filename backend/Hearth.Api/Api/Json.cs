using System.Globalization;
using System.Text.Json;
using System.Text.Json.Serialization;

namespace Hearth.Api.Api;

public static class Json
{
    /// <summary>Wire format shared with the frontend: snake_case fields, "HH:mm" times.</summary>
    public static void Configure(JsonSerializerOptions o)
    {
        o.PropertyNamingPolicy = JsonNamingPolicy.SnakeCaseLower;
        o.Converters.Add(new TimeOnlyHourMinute());
    }

    /// <summary>
    /// The browser's &lt;input type="time"&gt; gives "HH:mm", which the default converter rejects.
    /// Accepts "HH:mm" or "HH:mm:ss"; writes "HH:mm".
    /// </summary>
    private sealed class TimeOnlyHourMinute : JsonConverter<TimeOnly>
    {
        private static readonly string[] Formats = ["HH:mm", "HH:mm:ss"];

        public override TimeOnly Read(ref Utf8JsonReader reader, Type typeToConvert, JsonSerializerOptions options) =>
            TimeOnly.TryParseExact(reader.GetString(), Formats, CultureInfo.InvariantCulture, DateTimeStyles.None, out var t)
                ? t
                : throw new JsonException("Expected a time as HH:mm.");

        public override void Write(Utf8JsonWriter writer, TimeOnly value, JsonSerializerOptions options) =>
            writer.WriteStringValue(value.ToString("HH:mm", CultureInfo.InvariantCulture));
    }
}
