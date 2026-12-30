import { readFileSync } from 'node:fs'
import { defineConfig } from 'vitest/config'
import vue from '@vitejs/plugin-vue'

export default defineConfig(({ command, mode }) => ({
  plugins: [vue()],
  test: { include: ['src/**/*.test.ts'] },
  server: {
    host: '127.0.0.1',
    https: command === 'serve' && mode !== 'test' ? {
      key: readFileSync('../.local/tls/key.pem'),
      cert: readFileSync('../.local/tls/cert.pem'),
    } : undefined,
    proxy: { '/api': 'http://127.0.0.1:8080' },
  },
}))
