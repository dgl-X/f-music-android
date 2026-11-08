package org.familymusic.client;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import org.junit.Test;
import static org.junit.Assert.*;

public class CoverImageDataTest {
    @Test public void acceptsExactLimitWithoutChangingBytes() throws Exception {
        byte[] bytes = new byte[CoverImageData.MAX_BYTES];
        bytes[0] = 17; bytes[bytes.length - 1] = 42;
        assertArrayEquals(bytes, CoverImageData.read(new ByteArrayInputStream(bytes)));
    }

    @Test public void rejectsOneByteOverLimit() {
        IOException error = assertThrows(IOException.class, () ->
                CoverImageData.read(new ByteArrayInputStream(new byte[CoverImageData.MAX_BYTES + 1])));
        assertEquals("Обложка больше 12 МиБ", error.getMessage());
    }

    @Test public void rejectsMissingStreamAndPropagatesReadFailure() {
        assertThrows(IOException.class, () -> CoverImageData.read(null));
        IOException expected = new IOException("read failed");
        IOException actual = assertThrows(IOException.class, () -> CoverImageData.read(new InputStream() {
            @Override public int read() throws IOException { throw expected; }
        }));
        assertSame(expected, actual);
    }
}
