package org.familymusic.client;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;

/** Reads the selected image with a strict bound; caller owns and closes the stream. */
final class CoverImageData {
    static final int MAX_BYTES = 12 * 1024 * 1024;

    private CoverImageData() {}

    static byte[] read(InputStream input) throws IOException {
        if (input == null) throw new IOException("Не удалось открыть изображение");
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[64 * 1024];
        int read;
        while ((read = input.read(buffer)) != -1) {
            if (read > MAX_BYTES - output.size()) throw new IOException("Обложка больше 12 МиБ");
            output.write(buffer, 0, read);
        }
        return output.toByteArray();
    }
}
