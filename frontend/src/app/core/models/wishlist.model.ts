import { ImageSize } from './image-size.model';
import { User } from './user.model';

// Бажання з вішліста (dto/wishlist/WishlistItemResponse)
export interface WishlistItem {
  id: number;
  title: string;
  description: string | null;
  imageUrl: string | null;
  imageSize: ImageSize | null; // для мозаїки: висота плитки відома ще до завантаження фото
  owner: User;              // чиє це бажання
  createdAt: string;
  fulfilled: boolean;       // подарунок отримано
  fulfilledAt: string | null;
}
