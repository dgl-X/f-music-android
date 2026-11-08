package org.familymusic.client;

import java.io.IOException;
import org.json.JSONObject;

final class UploadProgress {
    static long start(JSONObject response, long size) throws IOException {
        if (integer(response, "size") != size) throw new IOException("Размер файла изменился: выберите файл заново");
        long offset = integer(response, "offset");
        if (offset < 0 || offset > size) throw new IOException("Сервер вернул неверную позицию загрузки");
        return offset;
    }
    static long acknowledged(JSONObject response, long expected, long size) throws IOException {
        long offset = integer(response, "offset");
        if (offset != expected || offset < 0 || offset > size || response.optBoolean("processing") && offset != size)
            throw new IOException("Сервер не подтвердил переданную часть: продолжите загрузку повторно");
        return offset;
    }
    private static long integer(JSONObject response, String key) throws IOException {
        Object value = response.opt(key);
        if (!(value instanceof Number)) throw new IOException("Некорректный ответ загрузки");
        Number number = (Number)value;
        long result = number.longValue();
        if (number.doubleValue() != (double)result) throw new IOException("Некорректный ответ загрузки");
        return result;
    }
}
