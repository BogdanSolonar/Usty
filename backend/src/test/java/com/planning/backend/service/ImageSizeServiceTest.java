package com.planning.backend.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.planning.backend.dto.ImageSize;

class ImageSizeServiceTest {

    @TempDir
    Path uploads;

    private ImageSizeService sizes;

    @BeforeEach
    void setUp() throws IOException {
        sizes = new ImageSizeService(new ImageStorageService(uploads.toString(), null));
    }

    @Test
    void readsSizeFromFileHeader() throws IOException {
        ImageIO.write(new BufferedImage(300, 200, BufferedImage.TYPE_INT_RGB), "png",
                uploads.resolve("covers/a.png").toFile());

        assertEquals(new ImageSize(300, 200), sizes.sizeOf("/uploads/covers/a.png"));
    }

    @Test
    void sizeIsCachedByUrl() throws IOException {
        Path file = uploads.resolve("covers/b.png");
        ImageIO.write(new BufferedImage(40, 90, BufferedImage.TYPE_INT_RGB), "png", file.toFile());
        sizes.sizeOf("/uploads/covers/b.png");

        Files.delete(file); // імена файлів незмінні, тож другий запит відповідає з кешу

        assertEquals(new ImageSize(40, 90), sizes.sizeOf("/uploads/covers/b.png"));
    }

    @Test
    void unknownWhenFileIsMissingBrokenOrExternal() throws IOException {
        Files.writeString(uploads.resolve("covers/broken.jpg"), "not an image");

        assertNull(sizes.sizeOf(null));
        assertNull(sizes.sizeOf("/uploads/covers/missing.jpg"));
        assertNull(sizes.sizeOf("/uploads/covers/broken.jpg"));
        assertNull(sizes.sizeOf("https://example.com/photo.jpg"));
        assertNull(sizes.sizeOf("/uploads/../secrets.properties"));
    }
}
