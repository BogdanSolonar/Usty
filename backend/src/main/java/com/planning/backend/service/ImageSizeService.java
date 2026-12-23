package com.planning.backend.service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;

import org.springframework.stereotype.Service;

import com.planning.backend.dto.ImageSize;

// Розміри наших фото з /uploads — для мозаїки плиток на фронтенді.
// Читає лише заголовок файлу (без декодування пікселів) і запам'ятовує результат:
// імена файлів випадкові й ніколи не перезаписуються, тож кеш за URL завжди правильний.
// Немає файлу / формат, який ImageIO не знає (напр. WEBP) — null; тоді фронтенд виміряє фото сам після завантаження.
@Service
public class ImageSizeService {

    private static final int CACHE_LIMIT = 10_000;

    private final ImageStorageService storage;

    // Найдавніші записи витісняються, щоб кеш не ріс безмежно
    private final Map<String, Optional<ImageSize>> cache = Collections.synchronizedMap(
            new LinkedHashMap<>(256, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, Optional<ImageSize>> eldest) {
                    return size() > CACHE_LIMIT;
                }
            });

    public ImageSizeService(ImageStorageService storage) {
        this.storage = storage;
    }

    public ImageSize sizeOf(String imageUrl) {
        if (imageUrl == null) {
            return null;
        }
        return cache.computeIfAbsent(imageUrl, url -> read(storage.toLocalFile(url))).orElse(null);
    }

    private static Optional<ImageSize> read(Path file) {
        if (file == null || !Files.isRegularFile(file)) {
            return Optional.empty();
        }
        try (ImageInputStream in = ImageIO.createImageInputStream(file.toFile())) {
            if (in == null) {
                return Optional.empty();
            }
            Iterator<ImageReader> readers = ImageIO.getImageReaders(in);
            if (!readers.hasNext()) {
                return Optional.empty();
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(in, true, true);
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                return width > 0 && height > 0 ? Optional.of(new ImageSize(width, height)) : Optional.empty();
            } finally {
                reader.dispose();
            }
        } catch (IOException | RuntimeException e) {
            return Optional.empty(); // пошкоджений файл — не критично, плитка візьме розміри з браузера
        }
    }
}
