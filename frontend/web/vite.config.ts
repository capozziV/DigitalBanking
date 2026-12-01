/// <reference types="vitest/config" />
import path from 'node:path';
import tailwindcss from '@tailwindcss/vite';
import react from '@vitejs/plugin-react';
import { defineConfig } from 'vite';

/** Not a screen of its own: every module outside `src/pages`, plus the query Início shares with Minha conta. */
const isSharedByScreens = (id: string): boolean =>
  !id.includes('/src/pages/') || id.includes('/src/pages/home/use-home');

export default defineConfig({
  plugins: [react(), tailwindcss()],
  resolve: { alias: { '@': path.resolve(import.meta.dirname, 'src') } },
  server: { proxy: { '/bff': 'http://127.0.0.1:3000' } },
  build: {
    outDir: 'dist',
    rolldownOptions: {
      output: {
        // Few requests per screen: the edge speaks HTTP/1.1, so a dozen small chunks queue on six
        // connections. The entry keeps what the first render needs (React, the router, the session
        // and the guards); everything else shared by the screens (shell, design, components, Motion,
        // Radix) goes into one chunk loaded on demand, and each screen keeps its own chunk.
        codeSplitting: {
          groups: [
            { name: 'index', tags: ['$initial'], priority: 2 },
            { name: 'app', test: (id) => isSharedByScreens(id), priority: 1 },
          ],
        },
      },
    },
  },
  test: {
    environment: 'jsdom',
    setupFiles: ['./src/test/setup.ts'],
    globals: false,
    css: false,
  },
});
