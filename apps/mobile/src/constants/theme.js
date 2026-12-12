/**
 * Farmers2Customers (FCApp) — React Native Design System Tokens
 * Mirrored from the unified web @theme palette so mobile & web share one identity.
 */

export const COLORS = {
  // Brand
  brand: '#176B3A',
  brandDark: '#104D2C',
  brandHover: '#135A31',
  brandSoft: '#EAF5ED',
  accent: '#E9A23B',
  accentSoft: '#FDF5E6',

  // Text & Neutrals
  ink: '#17251D',
  inkSoft: '#68756C',
  muted: '#849288',
  canvas: '#FAF8F2',
  surface: '#FFFFFF',
  surfaceSunken: '#F3F0E6',
  line: '#E4E9E3',

  // Semantic Status
  success: '#228B55',
  successSoft: '#EAF6EF',
  warning: '#D9952E',
  warningSoft: '#FDF4E4',
  danger: '#D94B4B',
  dangerSoft: '#FDECEC',
  info: '#2563A8',
  infoSoft: '#E8F0FB',
  neutral: '#6B7280',
  neutralSoft: '#F1F3F4',

  // Interactive States
  focus: '#176B3A',
  disabledBg: '#EEF1EE',
  disabledFg: '#9AA59E',
};

export const SPACING = {
  xs: 4,
  sm: 8,
  md: 12,
  base: 16,
  lg: 20,
  xl: 24,
  xxl: 32,
};

export const RADII = {
  sm: 6,
  md: 10,
  lg: 16,
  xl: 20,
  pill: 999,
};

export const TYPOGRAPHY = {
  display: { fontSize: 26, lineHeight: 32, fontWeight: '800', letterSpacing: -0.4 },
  h1: { fontSize: 22, lineHeight: 28, fontWeight: '800', letterSpacing: -0.3 },
  h2: { fontSize: 17, lineHeight: 23, fontWeight: '700', letterSpacing: -0.2 },
  cardTitle: { fontSize: 14, lineHeight: 19, fontWeight: '700' },
  body: { fontSize: 15, lineHeight: 22, fontWeight: '400' },
  label: { fontSize: 13, lineHeight: 18, fontWeight: '600' },
  caption: { fontSize: 11, lineHeight: 15, fontWeight: '500' },
  price: { fontSize: 16, lineHeight: 20, fontWeight: '800', fontVariant: ['tabular-nums'] },
};

export const SHADOWS = {
  card: {
    shadowColor: '#17251D',
    shadowOffset: { width: 0, height: 1 },
    shadowOpacity: 0.06,
    shadowRadius: 3,
    elevation: 2,
  },
  floating: {
    shadowColor: '#17251D',
    shadowOffset: { width: 0, height: 4 },
    shadowOpacity: 0.12,
    shadowRadius: 10,
    elevation: 5,
  },
};

export const TOUCH_TARGET = {
  minSize: 44,
};

export const MOTION = {
  durationFast: 140,
  durationBase: 220,
  durationSlow: 320,
  pressedOpacity: 0.82,
};
