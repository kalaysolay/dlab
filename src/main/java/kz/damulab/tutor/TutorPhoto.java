package kz.damulab.tutor;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Base64;
import java.util.Iterator;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;

import org.springframework.http.HttpStatus;

/**
 * Готовит снимок к отправке провайдеру. Картинка полностью перерисовывается в новый JPEG:
 * вместе со старым файлом исчезают метаданные, в которых телефон хранит координаты съёмки.
 * Результат живёт только в памяти на время одного запроса.
 */
final class TutorPhoto {

    private static final int MAX_SOURCE_SIDE = 8000;
    private static final long MAX_SOURCE_PIXELS = 30_000_000L;
    private static final int MAX_SIDE = 1600;

    private TutorPhoto() {
    }

    static String toDataUrl(byte[] source) {
        try (ImageInputStream input = ImageIO.createImageInputStream(new ByteArrayInputStream(source))) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) {
                throw invalid();
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(input, true, true);
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                // Размер проверяем до распаковки: маленький файл может развернуться в гигабайты памяти.
                if (width > MAX_SOURCE_SIDE || height > MAX_SOURCE_SIDE
                        || (long) width * height > MAX_SOURCE_PIXELS) {
                    throw invalid();
                }
                return "data:image/jpeg;base64," + Base64.getEncoder().encodeToString(redraw(reader.read(0)));
            } finally {
                reader.dispose();
            }
        } catch (IOException | IllegalArgumentException ex) {
            throw invalid();
        }
    }

    private static byte[] redraw(BufferedImage image) throws IOException {
        double scale = Math.min(1.0, (double) MAX_SIDE / Math.max(image.getWidth(), image.getHeight()));
        int width = Math.max(1, (int) Math.round(image.getWidth() * scale));
        int height = Math.max(1, (int) Math.round(image.getHeight() * scale));
        BufferedImage result = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = result.createGraphics();
        try {
            // Белый фон нужен прозрачным PNG: иначе чёрный текст задачи оказался бы на чёрном.
            graphics.setColor(Color.WHITE);
            graphics.fillRect(0, 0, width, height);
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            graphics.drawImage(image, 0, 0, width, height, null);
        } finally {
            graphics.dispose();
        }
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        ImageIO.write(result, "jpg", output);
        return output.toByteArray();
    }

    private static TutorException invalid() {
        return new TutorException(HttpStatus.BAD_REQUEST, "tutor_photo_invalid");
    }
}
