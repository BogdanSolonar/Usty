// Рушій мозаїки ("тетріс") для плиток з фото: чиста логіка без Angular,
// тому результат детермінований — однакові дані й ширина дають однакову розкладку.
//
// 1. classify()  — за пропорцією фото (ширина / висота) обирає варіант плитки і її рамку
//    в безпечних межах (пресет розділу), щоб не різати об'єкт і не робити "смужок".
//    Ритм розділу (rhythm) робить частину плиток вертикальними / квадратними, щоб сітка
//    не складалася з однакових горизонтальних прямокутників (більшість фото — 3:2).
// 2. placeTiles() — кладе плитки по черзі в найнижчу колонку (masonry); широку плитку
//    кладе на 2 колонки лише там, де вони майже однакової висоти, інакше — звичайна горизонтальна.

export type TileVariant = 'portrait' | 'landscape' | 'wide-span' | 'square';
export type Orientation = 'portrait' | 'landscape';

/** Межі пропорції рамки [мін, макс] (ширина / висота). */
export type RatioBounds = readonly [number, number];

export interface MasonryPreset {
  /** Найменша ширина колонки на широкому екрані, px. */
  minColumnWidth: number;
  maxColumns: number;
  /** Проміжок між плитками, px (і по горизонталі, і по вертикалі). */
  gap: number;
  portrait: RatioBounds;
  landscape: RatioBounds;
  /** З якої пропорції фото може зайняти 2 колонки; null — ніколи. */
  wideFrom: number | null;
  wide: RatioBounds;
  /** М'яка перевага розділу: застосовується, лише якщо обрізка ≤ maxCropDelta. */
  prefer: Orientation | null;
  /** Наскільки рамка може відрізнятися від фото (1.4 = обрізати щонайбільше ~29% сторони). */
  maxCropDelta: number;
  /** Рамка, поки розміри фото невідомі. */
  fallbackRatio: number;
  /**
   * Ритм сітки: рамка для кожної плитки по колу (null — природна пропорція фото).
   * Застосовується, лише якщо обрізка ≤ rhythmMaxCrop; панорами й вузькі портрети лишаються як є.
   */
  rhythm: readonly (number | null)[];
  rhythmMaxCrop: number;
  /**
   * Виліт за лівий край сітки: для плиток лівої колонки по черзі — частка від доступного місця
   * зліва (0 — рівно по лінії, 1 — на весь доступний виліт). Плитка стає ширшою назовні,
   * тож проміжки між плитками не змінюються і перекриттів не буває.
   */
  bleed: readonly number[];
  /** Найбільший виліт, px (фактичний — не більше, ніж вільного місця до краю екрана). */
  bleedMax: number;
}

export interface TileFrame {
  variant: TileVariant;
  /** Пропорція рамки плитки (ширина / висота). */
  ratio: number;
  /** object-position: портретам — трохи вище центру, там зазвичай обличчя. */
  focus: string;
}

export interface TilePlacement extends TileFrame {
  column: number; // 1-based, для grid-column
  span: number;   // 1 або 2 колонки
  row: number;    // 1-based рядок сітки (рядки по ROW_UNIT px)
  rows: number;
  /** На скільки px плитка виходить за лівий край сітки (0 — рівно по лінії). */
  bleed: number;
}

/** Висота одного рядка сітки, px: плитки вирівнюються з точністю до нього. */
export const ROW_UNIT = 4;

const SQUARE_BAND: RatioBounds = [0.85, 1.15];
const PORTRAIT_FOCUS = '50% 25%';

const clamp = (v: number, [min, max]: RatioBounds) => Math.min(max, Math.max(min, v));
const cropDelta = (photo: number, frame: number) => Math.max(photo / frame, frame / photo);

/**
 * Варіант і рамка для фото з пропорцією `ratio` (null — розміри ще невідомі).
 * `slot` — номер плитки в сітці, за ним береться крок ритму.
 */
export function classify(ratio: number | null, p: MasonryPreset, allowWide: boolean, slot = 0): TileFrame {
  const beat = p.rhythm.length ? p.rhythm[slot % p.rhythm.length] : null;

  // розміри невідомі: беремо крок ритму (тоді після вимірювання рамка зазвичай не зміниться)
  if (!ratio || !isFinite(ratio)) {
    return frame(beat ?? p.fallbackRatio, p);
  }

  // ритм: частина плиток — вертикальні / квадратні, якщо обрізка помірна
  const wide = allowWide && p.wideFrom !== null && ratio >= p.wideFrom;
  if (beat !== null && !wide && cropDelta(ratio, beat) <= p.rhythmMaxCrop) {
    return frame(beat, p);
  }

  let result: TileFrame;
  if (ratio < SQUARE_BAND[0]) {
    result = { variant: 'portrait', ratio: clamp(ratio, p.portrait), focus: PORTRAIT_FOCUS };
  } else if (ratio <= SQUARE_BAND[1]) {
    result = { variant: 'square', ratio: 1, focus: 'center' };
  } else if (allowWide && p.wideFrom !== null && ratio >= p.wideFrom) {
    result = { variant: 'wide-span', ratio: clamp(ratio, p.wide), focus: 'center' };
  } else {
    result = { variant: 'landscape', ratio: clamp(ratio, p.landscape), focus: 'center' };
  }

  // перевага розділу (напр. мрії — вертикальні кадри): лише якщо обрізка безпечна
  if (p.prefer === 'portrait' && result.variant !== 'portrait') {
    const target = p.portrait[1];
    if (cropDelta(ratio, target) <= p.maxCropDelta) {
      result = { variant: 'portrait', ratio: target, focus: PORTRAIT_FOCUS };
    }
  } else if (p.prefer === 'landscape' && result.variant !== 'landscape' && result.variant !== 'wide-span') {
    const target = p.landscape[0];
    if (cropDelta(ratio, target) <= p.maxCropDelta) {
      result = { variant: 'landscape', ratio: target, focus: 'center' };
    }
  }
  return result;
}

function frame(ratio: number, p: MasonryPreset): TileFrame {
  if (ratio < SQUARE_BAND[0]) return { variant: 'portrait', ratio: clamp(ratio, p.portrait), focus: PORTRAIT_FOCUS };
  if (ratio <= SQUARE_BAND[1]) return { variant: 'square', ratio, focus: 'center' };
  return { variant: 'landscape', ratio: clamp(ratio, p.landscape), focus: 'center' };
}

/** Скільки колонок: телефон — 1, планшет — 2, ширше — скільки влізе (від 3 до maxColumns). */
export function columnCount(width: number, p: MasonryPreset): number {
  if (width < 560) return 1;
  if (width < 900) return 2;
  const fit = Math.floor((width + p.gap) / (p.minColumnWidth + p.gap));
  return Math.max(3, Math.min(p.maxColumns, fit));
}

/**
 * Розкладка плиток: кожна — в найнижчу колонку. Широка плитка займає 2 колонки, лише якщо
 * сусідні колонки різняться по висоті не більше ніж на чверть ширини колонки (інакше — дірка),
 * тоді вона стає звичайною горизонтальною.
 * `edgeRoom` — скільки px вільно зліва від сітки до краю екрана (для вильоту).
 */
export function placeTiles(
  ratios: readonly (number | null)[],
  width: number,
  p: MasonryPreset,
  edgeRoom = 0,
): { columns: number; placements: TilePlacement[] } {
  const columns = columnCount(width, p);
  const colWidth = Math.max(0, (width - p.gap * (columns - 1)) / columns);
  const heights = new Array<number>(columns).fill(0); // висота колонок у рядках сітки
  const tolerance = Math.ceil((colWidth * 0.25) / ROW_UNIT);
  // на телефоні (1 колонка) — без вильоту; інакше не ближче 12 px до краю екрана
  const maxBleed = columns >= 2 ? Math.max(0, Math.min(p.bleedMax, edgeRoom - 12)) : 0;
  let leftTiles = 0; // плитки лівої колонки — для черги вильоту

  const placements = ratios.map((ratio, slot) => {
    let tile = classify(ratio, p, columns >= 3, slot);
    let span = 1;
    let column = 0;

    if (tile.variant === 'wide-span') {
      let best = -1;
      for (let c = 0; c + 1 < columns; c++) {
        const fits = Math.abs(heights[c] - heights[c + 1]) <= tolerance;
        if (fits && (best < 0 || Math.max(heights[c], heights[c + 1]) < Math.max(heights[best], heights[best + 1]))) {
          best = c;
        }
      }
      if (best >= 0) {
        span = 2;
        column = best;
      } else {
        tile = { variant: 'landscape', ratio: clamp(ratio ?? p.fallbackRatio, p.landscape), focus: 'center' };
      }
    }
    if (span === 1) {
      column = heights.indexOf(Math.min(...heights));
    }

    const beat = column === 0 && p.bleed.length ? p.bleed[leftTiles++ % p.bleed.length] : 0;
    const bleed = Math.round(beat * maxBleed);

    const tileWidth = colWidth * span + p.gap * (span - 1) + bleed;
    const rows = Math.ceil((tileWidth / tile.ratio + p.gap) / ROW_UNIT);
    const top = Math.max(...heights.slice(column, column + span));
    for (let c = column; c < column + span; c++) heights[c] = top + rows;

    return { ...tile, column: column + 1, span, row: top + 1, rows, bleed };
  });

  return { columns, placements };
}
