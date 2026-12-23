import { MasonryPreset } from './masonry-layout';

// Один рушій — різний ритм для кожного розділу.
// Межі рамок (portrait / landscape / wide) не дають різати фото надто сильно
// і не дають плиткам ставати "смужками".
// fallbackRatio — 3:2, найчастіша пропорція фото: поки розміри невідомі, рамка вже, найімовірніше, правильна.
// rhythm — рамки по колу (null — природна пропорція): так частина плиток стає вертикальною
// чи квадратною і сітка "дихає", навіть коли всі фото горизонтальні 3:2.
// Широка плитка на 2 колонки — лише для справжніх панорам (від 2:1), і вона не вища за звичайну.
// bleed — виліт плиток лівої колонки за лівий край сітки по черзі (частка від bleedMax):
// лівий край не йде рівною лінією, а проміжки між плитками не змінюються.
export const MASONRY_PRESETS = {
  // Побачення: збалансована суміш горизонтальних, вертикальних і квадратних
  dates: {
    minColumnWidth: 230,
    maxColumns: 4,
    gap: 16,
    portrait: [0.72, 0.85],
    landscape: [1.2, 1.6],
    wideFrom: 2,
    wide: [2, 2.6],
    prefer: null,
    maxCropDelta: 1.4,
    fallbackRatio: 1.5,
    rhythm: [null, 0.78, null, 1, 0.8, null, null, 0.78, 1.25],
    rhythmMaxCrop: 1.95,
    bleed: [0, 1, 0.4, 0, 0.75],
    bleedMax: 56,
  },
  // Вішліст: щільніший ритм — нижчі портрети, більше квадратів, без широких плиток
  wishlist: {
    minColumnWidth: 300,
    maxColumns: 4,
    gap: 14,
    portrait: [0.8, 0.85],
    landscape: [1.2, 1.5],
    wideFrom: null,
    wide: [2, 2.6],
    prefer: null,
    maxCropDelta: 1.4,
    fallbackRatio: 1.5,
    rhythm: [null, 1, 0.85, null, 1, 0.82, null],
    rhythmMaxCrop: 1.9,
    bleed: [0, 0.8, 0, 0.5],
    bleedMax: 40,
  },
  // Мрії: розміреніше, "журнальна" подача — більше вертикальних кадрів
  dreams: {
    minColumnWidth: 340,
    maxColumns: 3,
    gap: 22,
    portrait: [0.66, 0.8],
    landscape: [1.25, 1.7],
    wideFrom: 2,
    wide: [2, 2.6],
    prefer: 'portrait',
    maxCropDelta: 1.4,
    fallbackRatio: 1.5,
    rhythm: [0.75, null, 0.8, 1, null, 0.72],
    rhythmMaxCrop: 2,
    bleed: [1, 0, 0.6, 0],
    bleedMax: 72,
  },
} as const satisfies Record<string, MasonryPreset>;

export type MasonryCategory = keyof typeof MASONRY_PRESETS;
