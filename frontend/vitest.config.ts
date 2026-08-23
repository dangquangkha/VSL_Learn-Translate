import path from 'path'
import react from '@vitejs/plugin-react'
import { defineConfig } from 'vitest/config'

export default defineConfig({
  plugins: [react()],
  // vitest.config.ts KHÔNG kế thừa resolve.alias từ vite.config.ts, nên phải
  // khai lại cả hai alias ở đây. Thứ tự giống vite.config.ts: "@shared" trước
  // "@", vì "@shared/..." cũng bắt đầu bằng "@".
  //
  // Dạng MẢNG, không phải object: dạng object không resolve được subpath
  // "@shared/landmarks" — xem tools/recorder-lite/vite.config.ts.
  resolve: {
    alias: [
      { find: '@shared', replacement: path.resolve(__dirname, '../shared') },
      { find: '@', replacement: path.resolve(__dirname, './src') },
    ],
  },
  test: {
    environment: 'jsdom',
    setupFiles: ['./tests/setup.ts'],
    clearMocks: true,
  },
})
