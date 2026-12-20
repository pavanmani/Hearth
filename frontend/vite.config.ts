/// <reference types="vitest/config" />
import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'
import tailwindcss from '@tailwindcss/vite'
import { VitePWA } from 'vite-plugin-pwa'
import { BRAND } from './src/config/brand.ts'

export default defineConfig({
  plugins: [
    react(),
    tailwindcss(),
    {
      name: 'brand-html',
      transformIndexHtml: (html) => html.replaceAll('%APP_NAME%', BRAND.name).replaceAll('%APP_DESCRIPTION%', BRAND.description),
    },
    VitePWA({
      registerType: 'autoUpdate',
      pwaAssets: { image: 'public/favicon.svg', overrideManifestIcons: true },
      manifest: {
        name: BRAND.name,
        short_name: BRAND.name,
        description: BRAND.description,
        theme_color: '#1f4d3a',
        background_color: '#f2f4ef',
        display: 'standalone',
        start_url: '/',
      },
      workbox: {
        navigateFallback: '/index.html',
        // API calls must always reach the server, never fall back to the cached app shell.
        navigateFallbackDenylist: [/^\/api\//],
        globPatterns: ['**/*.{js,css,html,woff2,png,svg,ico}'],
        // Push notifications (public/push-sw.js): the nightly money reminder.
        importScripts: ['push-sw.js'],
      },
    }),
  ],
  // In dev, the API runs separately (dotnet run in backend/Hearth.Api); in production it serves this app itself.
  server: { proxy: { '/api': 'http://127.0.0.1:5080' } },
  test: { environment: 'node' },
})
