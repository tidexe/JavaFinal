import { fileURLToPath, URL } from 'node:url'

import vue from '@vitejs/plugin-vue'
import { defineConfig } from 'vitest/config'

export default defineConfig({
  plugins: [vue()],
  resolve: {
    alias: {
      '@': fileURLToPath(new URL('./src', import.meta.url)),
      // Element Plus is externalised by Vitest and loaded through Node's native ESM,
      // where async-validator's CJS default export breaks interop. Point at its ESM build.
      'async-validator': fileURLToPath(
        new URL('./node_modules/async-validator/dist-web/index.js', import.meta.url)
      ),
    },
  },
  test: {
    environment: 'jsdom',
    include: ['src/**/*.spec.js'],
    setupFiles: ['./src/test/setup.js'],
    restoreMocks: true,
    clearMocks: true,
    server: {
      deps: {
        // Let Vite transform Element Plus so its `import AsyncValidator from
        // 'async-validator'` gets CJS interop under Node ESM (Vitest's runner).
        inline: ['element-plus'],
      },
    },
  },
})
