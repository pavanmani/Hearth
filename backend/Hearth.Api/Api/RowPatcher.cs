using System.Reflection;
using System.Text.Json;
using Hearth.Api.Data;

namespace Hearth.Api.Api;

/// <summary>Thrown for a request body the API can't accept; becomes a 400 response.</summary>
public class BadRowException(string message) : Exception(message);

/// <summary>
/// Copies the fields present in a JSON object onto an entity, so PATCH and upsert change only
/// what the client sent (like Supabase did). Unknown fields, id and created_at are rejected.
/// </summary>
public static class RowPatcher<T> where T : class, IEntity
{
    private static readonly NullabilityInfoContext Nullability = new();

    private static readonly Dictionary<string, (PropertyInfo Prop, bool Nullable)> Fields =
        typeof(T).GetProperties()
            .Where(p => p.CanWrite && p.Name is not (nameof(IEntity.Id) or nameof(IHasCreatedAt.CreatedAt)))
            .ToDictionary(
                p => JsonNamingPolicy.SnakeCaseLower.ConvertName(p.Name),
                p => (p, Nullability.Create(p).WriteState == NullabilityState.Nullable));

    public static void Apply(T entity, JsonElement body, JsonSerializerOptions options)
    {
        if (body.ValueKind != JsonValueKind.Object) throw new BadRowException("Expected a JSON object.");
        foreach (var field in body.EnumerateObject())
        {
            if (!Fields.TryGetValue(field.Name, out var target))
                throw new BadRowException($"Unknown or read-only field '{field.Name}'.");
            if (field.Value.ValueKind == JsonValueKind.Null)
            {
                if (!target.Nullable) throw new BadRowException($"'{field.Name}' can't be null.");
                target.Prop.SetValue(entity, null);
                continue;
            }
            try
            {
                target.Prop.SetValue(entity, field.Value.Deserialize(target.Prop.PropertyType, options));
            }
            catch (Exception e) when (e is JsonException or FormatException or InvalidOperationException)
            {
                throw new BadRowException($"Invalid value for '{field.Name}'.");
            }
        }
    }
}
