import { ImageSize } from './image-size.model';
import { User } from './user.model';

// Побачення: ідея -> заплановано -> реалізовано (dto/date/DateResponse на бекенді)
export type DateStatus = 'IDEA' | 'PLANNED' | 'COMPLETED';

export interface QualityBreakdown {
  sharpness: number;    // чіткість 0..100
  lighting: number;     // освітлення
  people: number;       // люди в кадрі
  faces: number;        // скільки облич знайдено
  composition: number;  // композиція
  location: number;     // фон і кольори
  resolution: number;   // роздільна здатність
}

export interface DatePhoto {
  id: number;
  photoUrl: string;
  size: ImageSize | null;
  uploadedBy: User;
  uploadedAt: string;
  qualityScore: number;         // 1..100
  qualityVerdict: string;       // "Чудове світло, чіткий кадр, видно вас обох"
  qualityBreakdown: QualityBreakdown | null;
}

export interface DateIdea {
  id: number;
  title: string;
  description: string | null;
  coverImageUrl: string | null;
  coverSize: ImageSize | null;
  status: DateStatus;
  createdAt: string;            // у прихованого (hidden) — null
  createdBy: User;
  plannedDate: string | null;   // "2026-12-05"
  plannedNote: string | null;   // у таємного — підказка для партнера
  initiatedBy: User | null;
  completedAt: string | null;   // "2026-12-05"
  photos: DatePhoto[];
  secret: boolean;              // заплановане як таємне
  // Чуже таємне побачення очима партнера: назва "Таємне побачення", без фото й опису, id від'ємний.
  // Саму ідею бекенд тим часом віддає окремо — як звичайну ідею, щоб її не можна було вгадати.
  hidden: boolean;
  latitude: number | null;      // точка на мапі побачень; null — місце не вказане
  longitude: number | null;
  // Записки "що сподобалося найбільше": моя (першою) і партнерова — лише якщо я вже написав(ла) свою
  notes: DateNote[];
  partnerNoteWaiting: boolean;  // партнер уже написав, а я ще ні
}

export interface DateNote {
  author: User;
  text: string;
  updatedAt: string;
}

export interface Place {
  latitude: number;
  longitude: number;
}

// Точка побачення на мапі, якщо вказана
export function datePlace(d: DateIdea): Place | null {
  return d.latitude != null && d.longitude != null ? { latitude: d.latitude, longitude: d.longitude } : null;
}

// Обкладинка побачення; у реалізованого без обкладинки — перше фото з побачення
export function dateCover(d: DateIdea): string | null {
  return d.coverImageUrl ?? d.photos[0]?.photoUrl ?? null;
}

// Розміри саме тієї картинки, яку повертає dateCover
export function dateCoverSize(d: DateIdea): ImageSize | null {
  return d.coverImageUrl ? d.coverSize : (d.photos[0]?.size ?? null);
}
