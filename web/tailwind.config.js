/** @type {import('tailwindcss').Config} */
export default {
  content: ['./index.html', './src/**/*.{ts,tsx}'],
  darkMode: 'class',
  theme: {
    extend: {
      fontFamily: {
        sans: ['"Plus Jakarta Sans Variable"', 'system-ui', 'sans-serif'],
        mono: ['"JetBrains Mono Variable"', 'ui-monospace', 'monospace'],
      },
      colors: {
        brand: {
          50: '#eef2ff', 100: '#e0e7ff', 200: '#c7d2fe', 300: '#a5b4fc', 400: '#818cf8',
          500: '#6366f1', 600: '#5b5bd6', 700: '#4f46e5', 800: '#3730a3', 900: '#312e81',
        },
        ink: { DEFAULT: '#1f2340', soft: '#5b6078', muted: '#8a8fa8' },
        canvas: { DEFAULT: '#f6f7fb', dark: '#0e1020' },
        panel: { dark: '#171a2e', line: '#262a44' },
      },
      boxShadow: {
        card: '0 1px 2px rgba(31,35,64,0.04), 0 4px 14px rgba(31,35,64,0.05)',
        lift: '0 8px 24px rgba(99,102,241,0.25)',
      },
      backgroundImage: {
        'brand-gradient': 'linear-gradient(90deg, #5b8def 0%, #7b6cf0 50%, #8b4fe0 100%)',
        'sidebar-gradient': 'linear-gradient(180deg, #6b93f1 0%, #7a7cf2 45%, #8a5ef0 100%)',
        'avatar-gradient': 'linear-gradient(135deg, #6b8cf3 0%, #7c5cf0 100%)',
      },
      keyframes: {
        'fade-in': { from: { opacity: '0', transform: 'translateY(4px)' }, to: { opacity: '1', transform: 'none' } },
      },
      animation: { 'fade-in': 'fade-in .18s ease-out' },
    },
  },
  plugins: [],
};
