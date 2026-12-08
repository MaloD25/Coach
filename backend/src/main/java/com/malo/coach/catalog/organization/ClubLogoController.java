package com.malo.coach.catalog.organization;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.HexFormat;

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
        return logo(id, false);
    }

    @GetMapping(value = "/api/club-logos/{id}.png", params = "size=64")
    public ResponseEntity<byte[]> thumbnail(@PathVariable String id) {
        return logo(id, true);
    }

    private ResponseEntity<byte[]> logo(String id, boolean compact) {
        if (directory == null || !ClubLogoReference.isValid(id)) {
            return ResponseEntity.notFound().build();
        }
        byte[] original = readPng(directory.resolve(id + ".png"));
        if (original == null) return ResponseEntity.notFound().build();

        byte[] variant = compact ? readPng(directory.resolve("64").resolve(variantName(id, original))) : null;
        return ResponseEntity.ok().contentType(MediaType.IMAGE_PNG)
                .cacheControl(CacheControl.noStore()).body(variant == null ? original : variant);
    }

    private static byte[] readPng(Path file) {
        try {
            // Comparing the real paths also rejects redirected ancestors and Windows junctions.
            if (!Files.isDirectory(file.getParent(), LinkOption.NOFOLLOW_LINKS)
                    || !Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)
                    || !file.toRealPath().equals(file)) {
                return null;
            }
            try (var stream = Files.newInputStream(file, LinkOption.NOFOLLOW_LINKS)) {
                byte[] bytes = stream.readNBytes(MAX_BYTES + 1);
                if (bytes.length <= PNG_SIGNATURE.length || bytes.length > MAX_BYTES
                        || !Arrays.equals(bytes, 0, PNG_SIGNATURE.length, PNG_SIGNATURE, 0, PNG_SIGNATURE.length)) {
                    return null;
                }
                return bytes;
            }
        } catch (IOException | SecurityException exception) {
            return null;
        }
    }

    static String variantName(String id, byte[] original) {
        try {
            byte[] fingerprint = MessageDigest.getInstance("SHA-256").digest(original);
            return id + "-" + HexFormat.of().formatHex(fingerprint) + ".png";
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 indisponible.", exception);
        }
    }
}
