// Розміри фото в пікселях (dto/ImageSize на бекенді). null — бекенд не зміг прочитати файл
// (напр. WEBP); тоді мозаїка виміряє фото сама, щойно воно завантажиться.
export interface ImageSize {
  width: number;
  height: number;
}
