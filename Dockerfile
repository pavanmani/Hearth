# Hearth: the React app and the .NET API in one image. The API serves the app.
# Build: docker compose build   (see compose.yaml and README → "Put it on your server")

# 1. Frontend → static files
FROM node:24-alpine AS web
WORKDIR /src/frontend
COPY frontend/package.json frontend/package-lock.json ./
RUN npm ci
COPY frontend/ ./
RUN npm run build

# 2. API → self-contained publish output
FROM mcr.microsoft.com/dotnet/sdk:10.0 AS api
WORKDIR /src/backend
COPY backend/Hearth.Api/Hearth.Api.csproj Hearth.Api/
RUN dotnet restore Hearth.Api
COPY backend/Hearth.Api/ Hearth.Api/
RUN dotnet publish Hearth.Api -c Release --no-restore -o /out

# 3. Runtime: ASP.NET runtime only, running as the image's non-root "app" user
FROM mcr.microsoft.com/dotnet/aspnet:10.0
WORKDIR /app
COPY --from=api /out ./
COPY --from=web /src/frontend/dist ./wwwroot
# The database lives on a volume at /data; create it owned by "app" so a new volume inherits that.
RUN mkdir /data && chown "$APP_UID" /data
USER $APP_UID
# Urls replaces the base image's HTTP_PORTS; clearing it avoids an "overriding" warning at startup.
ENV ASPNETCORE_ENVIRONMENT=Production \
    ASPNETCORE_HTTP_PORTS= \
    Urls=http://0.0.0.0:8080 \
    ConnectionStrings__Hearth="Data Source=/data/hearth.db" \
    DOTNET_CLI_TELEMETRY_OPTOUT=1
EXPOSE 8080
VOLUME /data
ENTRYPOINT ["dotnet", "Hearth.Api.dll"]
