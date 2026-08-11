package com.avnagems.api.media;

import com.avnagems.api.common.ApiException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Locale;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * Admin media upload. Accepts an image or video file (multipart) and stores it under
 * {@code avna.media.dir}, returning the public URL it is served at ({@code /media/<name>}).
 * Admin-only — the {@code /api/admin/**} matcher in SecurityConfig already gates it to ADMIN.
 */
@RestController
@RequestMapping("/api/admin/media")
public class MediaController {

    private static final String ALLOWED_EXT = "\\.(jpg|jpeg|png|webp|gif|mp4|webm|mov)";

    private final Path mediaDir;

    public MediaController(@Value("${avna.media.dir:./media}") String dir) {
        this.mediaDir = Paths.get(dir).toAbsolutePath().normalize();
    }

    /** Response body: the public URL and stored file name of the uploaded media. */
    public record UploadResponse(String url, String fileName) {}

    @PostMapping
    public UploadResponse upload(@RequestParam("file") MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "EMPTY_FILE", "No file was uploaded");
        }
        String original = file.getOriginalFilename() == null ? "upload" : file.getOriginalFilename();
        String ext = "";
        int dot = original.lastIndexOf('.');
        if (dot >= 0) {
            ext = original.substring(dot).toLowerCase(Locale.ROOT);
        }
        if (!ext.matches(ALLOWED_EXT)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "UNSUPPORTED_TYPE",
                    "Only image (jpg, png, webp, gif) and video (mp4, webm, mov) files are allowed");
        }
        String name = UUID.randomUUID().toString().replace("-", "") + ext;
        try {
            Files.createDirectories(mediaDir);
            Path target = mediaDir.resolve(name).normalize();
            if (!target.startsWith(mediaDir)) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "BAD_PATH", "Invalid file name");
            }
            file.transferTo(target);
        } catch (IOException e) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "STORAGE_ERROR",
                    "Could not save the uploaded file");
        }
        return new UploadResponse("/media/" + name, name);
    }
}
