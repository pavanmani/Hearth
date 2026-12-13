/// <reference types="vitest/config" />
import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'
import tailwindcss from '@tailwindcss/vite'
import { VitePWA } from 'vite-plugin-pwa'
import { BRAND } from './src/config/brand'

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
      workbox: { navigateFallback: '/index.html', globPatterns: ['**/*.{js,css,html,woff2,png,svg,ico}'] },
    }),
  ],
  test: { environment: 'node' },
})
