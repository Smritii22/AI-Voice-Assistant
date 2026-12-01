package com.example.voiceassistant.provider.stt;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;

/** Builds a multipart/form-data request body (text fields plus one file) without any library. */
final class MultipartBody {

    private MultipartBody() {}

    static byte[] build(
            String boundary,
            Map<String, String> fields,
            String fileField,
            String fileName,
            String fileContentType,
            byte[] fileBytes) {
        ByteArrayOutputStream out = new ByteArrayOutputStream(fileBytes.length + 1024);
        for (Map.Entry<String, String> field : fields.entrySet()) {
            write(out, "--" + boundary + "\r\n");
            write(out, "Content-Disposition: form-data; name=\"" + field.getKey() + "\"\r\n\r\n");
            write(out, field.getValue() + "\r\n");
        }
        write(out, "--" + boundary + "\r\n");
        write(out, "Content-Disposition: form-data; name=\"" + fileField + "\"; filename=\"" + fileName + "\"\r\n");
        write(out, "Content-Type: " + fileContentType + "\r\n\r\n");
        out.writeBytes(fileBytes);
        write(out, "\r\n--" + boundary + "--\r\n");
        return out.toByteArray();
    }

    private static void write(ByteArrayOutputStream out, String text) {
        out.writeBytes(text.getBytes(StandardCharsets.UTF_8));
    }
}
