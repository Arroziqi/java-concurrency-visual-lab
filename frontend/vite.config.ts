import react from '@vitejs/plugin-react';
import { defineConfig } from 'vite';

// "vite build --mode demo" produces the static site that replays recorded runs (see .env.demo).
export default defineConfig({
  base: './',
  plugins: [react()],
  server: { port: 5173, strictPort: true },
});
