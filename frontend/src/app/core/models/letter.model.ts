import { User } from './user.model';

// Капсула часу: лист партнерові в майбутнє (dto/letter/* на бекенді).
// Надіслане не переглядається; отримувач бачить запечатаний конвертик, а текст — лише відкривши його.
export interface SealedLetter {
  id: number;
  author: User;
  createdAt: string; // коли написано (ISO-час)
}

export interface OpenedLetter extends SealedLetter {
  text: string;
}
