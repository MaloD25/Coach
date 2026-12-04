package com.malo.coach.catalog.organization;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.Arrays;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class ClubLogoController {
    private static final int MAX_BYTES = 2 * 1024 * 1024;
    private static final byte[] PNG_SIGNATURE = {(byte) 137, 80, 78, 71, 13, 10, 26, 10};
    private final Path directory;

    public ClubLogoController(@Value("${coach.club-logos.directory:${COACH_CLUB_LOGOS_DIRECTORY:}}") String directory) {
        this.directory = directory.isBlank() ? null : Path.of(directory).toAbsolutePath().normalize();
    }

    @GetMapping("/api/club-logos/{id}.png")
    public ResponseEntity<byte[]> logo(@PathVariable String id) {
        if (directory == null || !ClubLogoReference.isValid(id)) {
            return ResponseEntity.notFound().build();
        }
        Path file = directory.resolve(id + ".png");
        try {
            // Comparing the real paths also rejects redirected ancestors and Windows junctions.
            if (!Files.isDirectory(directory, LinkOption.NOFOLLOW_LINKS)
                    || !directory.toRealPath().equals(directory)
                    || !Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)
                    || !file.toRealPath().equals(file)) {
                return ResponseEntity.notFound().build();
            }
            try (var stream = Files.newInputStream(file, LinkOption.NOFOLLOW_LINKS)) {
                byte[] bytes = stream.readNBytes(MAX_BYTES + 1);
                if (bytes.length <= PNG_SIGNATURE.length || bytes.length > MAX_BYTES
                        || !Arrays.equals(bytes, 0, PNG_SIGNATURE.length, PNG_SIGNATURE, 0, PNG_SIGNATURE.length)) {
                    return ResponseEntity.notFound().build();
                }
                return ResponseEntity.ok().contentType(MediaType.IMAGE_PNG)
                        .cacheControl(CacheControl.noStore()).body(bytes);
            }
        } catch (IOException | SecurityException exception) {
            return ResponseEntity.notFound().build();
        }
    }
}
