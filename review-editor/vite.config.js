import { defineConfig } from 'vite'

export default defineConfig({
  build: {
    lib: {
      entry: 'src/main.js',
      name: 'ReviewEditorBundle',
      formats: ['iife'],
      fileName: () => 'review-editor.js',
    },
    outDir: 'dist',
    emptyOutDir: true,
    minify: true,
  },
})
