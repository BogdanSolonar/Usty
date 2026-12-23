// Моя пара: "наша дата" і красиві дати (dto/couple/CoupleResponse на бекенді)
export type MilestoneKind = 'DAYS' | 'WEEKS' | 'MONTHS' | 'YEARS' | 'HOURS' | 'MINUTES' | 'SECONDS' | 'HOLIDAY';

export interface Milestone {
  date: string;        // "2027-01-18"
  kind: MilestoneKind;
  value: number;       // 100 днів -> 100, друга річниця -> 2
  title: string;       // "100 наших днів"
  text: string;        // опис від нашого імені
}

export interface CoupleInfo {
  togetherSince: string | null; // "2026-10-10"; null — адмін ще не вказав
  today: Milestone[];           // красиві дати саме сьогодні
  next: Milestone | null;       // найближча наступна (лише одна — решта інтрига)
}
