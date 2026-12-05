/** @type {import('tailwindcss').Config} */
export default {
  darkMode: 'class',
  content: ['./index.html', './src/**/*.{js,ts,jsx,tsx}'],
  theme: {
    extend: {
      // Brand palette only. The former Material-3 token dump (purple `tertiary`,
      // unused *-fixed / surface-variant / inverse-primary levels) was pruned — every
      // token below is referenced in the codebase.
      colors: {
        // Brand core
        primary: '#735c00',              // olive-gold (headings, CTAs, accents)
        'primary-container': '#d4af37',  // brand gold
        'primary-fixed': '#ffe088',      // light gold highlight
        'on-primary': '#ffffff',
        'on-primary-container': '#554300',
        'emerald-accent': '#50C878',

        // Neutrals / surfaces
        background: '#fcf9f8',
        surface: '#fcf9f8',
        'cream-bg': '#FDFCF9',
        'pearl-white': '#FFFFFF',
        'surface-container-lowest': '#ffffff',
        'surface-container-low': '#f6f3f2',
        'surface-container': '#f0eded',
        'surface-container-high': '#eae7e7',
        'surface-container-highest': '#e4e2e1',

        // Text
        'on-background': '#1b1c1c',
        'on-surface': '#1b1c1c',
        'on-surface-variant': '#4d4635',
        secondary: '#5d5f5f',
        'on-secondary': '#ffffff',

        // Lines
        outline: '#7f7663',
        'outline-variant': '#d0c5af',

        // Inverse (dark sections)
        'inverse-surface': '#303030',
        'inverse-on-surface': '#f3f0ef',

        // Feedback
        error: '#ba1a1a',
        'error-container': '#ffdad6',
        'on-error': '#ffffff',
        'on-error-container': '#93000a',
      },
      borderRadius: { DEFAULT: '0.125rem', lg: '0.25rem', xl: '0.5rem', full: '0.75rem' },
      spacing: { 'section-gap': '120px', unit: '8px', gutter: '24px', 'margin-desktop': '64px', 'margin-mobile': '16px' },
      fontFamily: {
        'body-lg': ['Montserrat', 'sans-serif'], 'headline-md': ['Playfair Display', 'serif'],
        'display-lg': ['Playfair Display', 'serif'], 'body-md': ['Montserrat', 'sans-serif'],
        'headline-lg': ['Playfair Display', 'serif'], 'label-caps': ['Montserrat', 'sans-serif'],
        'headline-lg-mobile': ['Playfair Display', 'serif'],
      },
      fontSize: {
        'body-lg': ['18px', { lineHeight: '1.6', fontWeight: '400' }],
        'headline-md': ['24px', { lineHeight: '1.3', fontWeight: '500' }],
        'display-lg': ['48px', { lineHeight: '1.1', letterSpacing: '-0.02em', fontWeight: '700' }],
        'body-md': ['16px', { lineHeight: '1.5', fontWeight: '400' }],
        'headline-lg': ['32px', { lineHeight: '1.2', fontWeight: '600' }],
        'label-caps': ['12px', { lineHeight: '1.0', letterSpacing: '0.15em', fontWeight: '600' }],
        'headline-lg-mobile': ['28px', { lineHeight: '1.2', fontWeight: '600' }],
      },
    },
  },
  plugins: [require('@tailwindcss/forms'), require('@tailwindcss/container-queries')],
}
