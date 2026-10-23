package rentalhub_be.common.util;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Iterator;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageReadParam;
import javax.imageio.ImageReader;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.ImageOutputStream;
import org.springframework.web.multipart.MultipartFile;

/** Shared image decoding/encoding helpers used by avatar and room-image uploads. */
public final class ImageFileUtil {

    private ImageFileUtil() {
    }

    public static BufferedImage read(MultipartFile file, long maxPixels, long safeDecodePixels)
            throws ImageReadException {
        try (ImageInputStream input = ImageIO.createImageInputStream(file.getInputStream())) {
            if (input == null) {
                throw new ImageReadException("Không đọc được tệp ảnh", false, null);
            }

            Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) {
                throw new ImageReadException("Tệp không phải ảnh hợp lệ", false, null);
            }

            ImageReader reader = readers.next();
            try {
                reader.setInput(input);
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                if (width <= 0 || height <= 0) {
                    throw new ImageReadException("Tệp không phải ảnh hợp lệ", false, null);
                }

                long pixels = (long) width * height;
                if (pixels > maxPixels) {
                    throw new ImageReadException("Ảnh có kích thước quá lớn để xử lý", true, null);
                }

                ImageReadParam readParam = reader.getDefaultReadParam();
                if (pixels > safeDecodePixels) {
                    int factor = (int) Math.ceil(Math.sqrt((double) pixels / safeDecodePixels));
                    readParam.setSourceSubsampling(factor, factor, 0, 0);
                }

                BufferedImage image = reader.read(0, readParam);
                if (image == null) {
                    throw new ImageReadException("Tệp không phải ảnh hợp lệ", false, null);
                }
                return image;
            } finally {
                reader.dispose();
            }
        } catch (IOException exception) {
            throw new ImageReadException("Không đọc được tệp ảnh", false, exception);
        }
    }

    public static byte[] encodeJpeg(BufferedImage image, float quality) throws IOException {
        Iterator<ImageWriter> writers = ImageIO.getImageWritersByFormatName("jpeg");
        if (!writers.hasNext()) {
            throw new IOException("Không có bộ mã hoá JPEG");
        }

        ImageWriter writer = writers.next();
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        try (ImageOutputStream imageOutput = ImageIO.createImageOutputStream(output)) {
            writer.setOutput(imageOutput);
            ImageWriteParam params = writer.getDefaultWriteParam();
            if (params.canWriteCompressed()) {
                params.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
                params.setCompressionQuality(quality);
            }
            writer.write(null, new IIOImage(image, null, null), params);
            return output.toByteArray();
        } finally {
            writer.dispose();
        }
    }

    public static final class ImageReadException extends Exception {

        private final boolean tooLarge;

        public ImageReadException(String message, boolean tooLarge, Throwable cause) {
            super(message, cause);
            this.tooLarge = tooLarge;
        }

        public boolean isTooLarge() {
            return tooLarge;
        }
    }
}
