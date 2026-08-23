import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'
import path from 'path'

// https://vitejs.dev/config/
export default defineConfig({
  plugins: [react()],
  resolve: {
    // Alias khai ở DẠNG MẢNG, không phải object. Dạng object không resolve
    // được subpath "@shared/landmarks" và gây lỗi vite:import-analysis
    // "Failed to resolve import" — xem tools/recorder-lite/vite.config.ts.
    //
    // Thứ tự quan trọng: "@shared" phải đứng TRƯỚC "@", vì "@shared/..." cũng
    // bắt đầu bằng "@" nên sẽ bị "@" nuốt mất và trỏ nhầm vào ./src.
    alias: [
      { find: '@shared', replacement: path.resolve(__dirname, '../shared') },
      { find: '@', replacement: path.resolve(__dirname, './src') },
    ],
  },
  // Cho phép Web Worker dùng onnxruntime-web
  optimizeDeps: {
    exclude: ['onnxruntime-web'],
  },
  worker: {
    format: 'es',
  },
  server: {
    port: 5173,
    fs: {
      // Cho dev server đọc file ngoài root của frontend/ (shared/landmarks).
      // KHÔNG đặt strict: false — làm vậy tắt hẳn cơ chế giới hạn phục vụ file
      // của Vite và khiến allow thành vô nghĩa. allow một mình là đủ.
      allow: [path.resolve(__dirname, '..')],
    },
    proxy: {
      '/api': {
        target: 'http://localhost:8080',
        changeOrigin: true,
      },
    },
  },
})
