import { ImageSize } from './image-size.model';
import { User } from './user.model';

// Мрія (dto/dream/DreamResponse)
export interface Dream {
  id: number;
  title: string;
  description: string | null;
  imageUrl: string | null;
  imageSize: ImageSize | null; // для мозаїки: висота плитки відома ще до завантаження фото
  createdBy: User;
  createdAt: string;
  achieved: boolean;        // мрія здійснилась
  achievedAt: string | null;
}
