package com.isport.service;

import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;

import org.springframework.http.HttpStatus;
import org.springframework.web.multipart.MultipartFile;

import com.isport.exception.ApiException;

public final class ProfileImage {
    private static final int MAX_BYTES = 5 * 1024 * 1024;
    private static final int MAX_PIXELS = 16_000_000;
    private static final int SIZE = 512;

    private ProfileImage() {}

    // Seuls les pixels décodés puis réencodés sont conservés, sans nom de fichier ni EXIF.
    public static byte[] normalize(MultipartFile file) {
        if (file.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Le fichier est vide.");
        }
        if (file.getSize() > MAX_BYTES) {
            throw new ApiException(HttpStatus.PAYLOAD_TOO_LARGE, "La photo ne doit pas dépasser 5 Mo.");
        }
        try (var stream = file.getInputStream(); var input = new MemoryCacheImageInputStream(stream)) {
            var readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) throw invalidImage();
            var reader = readers.next();
            try {
                String format = reader.getFormatName();
                if (!"jpeg".equalsIgnoreCase(format) && !"png".equalsIgnoreCase(format)) {
                    throw invalidImage();
                }
                reader.setInput(input, true, true);
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                if (width < 1 || height < 1 || width > 8192 || height > 8192
                        || (long) width * height > MAX_PIXELS) {
                    throw new ApiException(HttpStatus.BAD_REQUEST, "Image trop grande (16 mégapixels, 8 192 px par côté maximum).");
                }
                int side = Math.min(width, height);
                var params = reader.getDefaultReadParam();
                params.setSourceRegion(new java.awt.Rectangle((width - side) / 2, (height - side) / 2, side, side));
                BufferedImage source = reader.read(0, params);
                int size = Math.min(side, SIZE);
                var result = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
                var graphics = result.createGraphics();
                try {
                    graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
                    graphics.drawImage(source, 0, 0, size, size, null);
                } finally {
                    graphics.dispose();
                }
                var output = new ByteArrayOutputStream();
                ImageIO.write(result, "png", output);
                return output.toByteArray();
            } finally {
                reader.dispose();
            }
        } catch (IOException | IllegalArgumentException e) {
            throw invalidImage();
        }
    }

    // Only called for already-normalized database images, never for raw uploads.
    public static byte[] portrait(byte[] image) {
        try (var stream = new java.io.ByteArrayInputStream(image);
             var out = new ByteArrayOutputStream()) {
            var source = ImageIO.read(stream);
            if (source == null) return null;
            int size = Math.min(112, source.getWidth());
            var thumb = new BufferedImage(size, size, BufferedImage.TYPE_INT_RGB);
            var g = thumb.createGraphics();
            try {
                g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
                g.drawImage(source, 0, 0, size, size, java.awt.Color.WHITE, null);
            } finally {
                g.dispose();
            }
            ImageIO.write(thumb, "jpeg", out);
            return out.toByteArray();
        } catch (IOException e) {
            // A damaged legacy photo should not make the player's card unavailable.
            return null;
        }
    }

    private static ApiException invalidImage() {
        return new ApiException(HttpStatus.BAD_REQUEST, "Choisis une image JPEG ou PNG valide.");
    }
}
