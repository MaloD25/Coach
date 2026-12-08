package com.malo.coach.catalog.organization;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;

import static org.junit.jupiter.api.Assertions.*;

class ClubLogoControllerTest {
    @TempDir Path temp;

    @Test
    void resolvesDirectIdsAndTheThreeHistoricalIdentities() {
        assertEquals(489L, ClubLogoReference.from("api-football", "489"));
        assertEquals(50L, ClubLogoReference.from("wikidata", "Q50602"));
        assertEquals(157L, ClubLogoReference.from("wikidata", "Q15789"));
        assertEquals(541L, ClubLogoReference.from("wikidata", "Q8682"));
        assertNull(ClubLogoReference.from("wikidata", "Q1"));
        assertNull(ClubLogoReference.from("manual", "489"));
        assertNull(ClubLogoReference.from("api-football", null));
    }

    @Test
    void servesAnInstalledPngAndReturnsNotFoundForInvalidOrMissingFiles() throws IOException {
        var image = new ByteArrayOutputStream();
        assertTrue(ImageIO.write(new BufferedImage(2, 2, BufferedImage.TYPE_INT_ARGB), "png", image));
        Files.write(temp.resolve("489.png"), image.toByteArray());
        Files.writeString(temp.resolve("42.png"), "hello");
        var controller = new ClubLogoController(temp.toString());
        var response = controller.logo("489");
        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals(MediaType.IMAGE_PNG, response.getHeaders().getContentType());
        assertArrayEquals(image.toByteArray(), response.getBody());
        for (String id : new String[] {"1", "42", "../489", "4/89", "4\\89", "0489", "489.png", "12345678901"}) {
            assertEquals(HttpStatus.NOT_FOUND, controller.logo(id).getStatusCode(), id);
        }
        assertEquals(HttpStatus.NOT_FOUND, new ClubLogoController("").logo("489").getStatusCode());
    }

    @Test
    void servesTheCompactVersionOnlyForItsMatchingOriginal() throws IOException {
        var originals = temp.resolve("50.png");
        var original = png(120);
        var compact = png(64);
        Files.write(originals, original);
        var variants = Files.createDirectory(temp.resolve("64"));
        Files.write(variants.resolve(ClubLogoController.variantName("50", original)), compact);
        var controller = new ClubLogoController(temp.toString());

        assertArrayEquals(original, controller.logo("50").getBody());
        var response = controller.thumbnail("50");
        assertArrayEquals(compact, response.getBody());
        assertEquals("no-store", response.getHeaders().getCacheControl());
        assertEquals(HttpStatus.NOT_FOUND, controller.thumbnail("../50").getStatusCode());

        byte[] replacement = png(130);
        Files.write(originals, replacement);
        assertArrayEquals(replacement, controller.thumbnail("50").getBody());
        Files.delete(originals);
        assertEquals(HttpStatus.NOT_FOUND, controller.thumbnail("50").getStatusCode());
    }

    private static byte[] png(int size) throws IOException {
        var image = new ByteArrayOutputStream();
        assertTrue(ImageIO.write(new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB), "png", image));
        return image.toByteArray();
    }

    @Test
    void rejectsASymbolicLinkForTheImageOrTheDirectory() throws IOException {
        var outside = Files.createDirectory(temp.resolve("outside"));
        var realFile = outside.resolve("50.png");
        assertTrue(ImageIO.write(new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB), "png", realFile.toFile()));
        try {
            Files.createSymbolicLink(temp.resolve("50.png"), realFile);
            Files.createSymbolicLink(temp.resolve("redirected"), outside);
        } catch (IOException | UnsupportedOperationException exception) {
            Assumptions.assumeTrue(false, "Création des liens indisponible : " + exception.getMessage());
        }
        assertEquals(HttpStatus.NOT_FOUND, new ClubLogoController(temp.toString()).logo("50").getStatusCode());
        assertEquals(HttpStatus.NOT_FOUND, new ClubLogoController(temp.resolve("redirected").toString())
                .logo("50").getStatusCode());
    }
}
