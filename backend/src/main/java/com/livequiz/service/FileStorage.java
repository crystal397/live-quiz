package com.livequiz.service;

import com.livequiz.config.AppProperties;
import com.livequiz.web.ApiException;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

/**
 * 배경 이미지를 디스크(도커 볼륨)에 저장한다.
 * 파일 이름은 서버가 랜덤으로 정하고, 내용의 첫 바이트로 진짜 이미지인지 확인한다.
 */
@Component
public class FileStorage {

    private static final Map<String, String> EXTENSIONS = Map.of(
            "png", "image/png", "jpg", "image/jpeg", "webp", "image/webp", "gif", "image/gif");
    private static final Pattern SAFE_NAME = Pattern.compile("[a-f0-9]{32}\\.(png|jpg|webp|gif)");

    private final Path dir;

    public FileStorage(AppProperties props) {
        this.dir = Path.of(props.uploadDir()).toAbsolutePath().normalize();
        try {
            Files.createDirectories(dir);
        } catch (IOException e) {
            throw new UncheckedIOException("업로드 폴더를 만들 수 없습니다: " + dir, e);
        }
    }

    public String saveImage(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw ApiException.badRequest("이미지 파일을 선택해 주세요.");
        }
        String ext;
        try (InputStream in = file.getInputStream()) {
            ext = detectExtension(in.readNBytes(12));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        if (ext == null) {
            throw ApiException.badRequest("PNG, JPG, WEBP, GIF 이미지만 올릴 수 있어요.");
        }
        String name = UUID.randomUUID().toString().replace("-", "") + "." + ext;
        try (InputStream in = file.getInputStream()) {
            Files.copy(in, dir.resolve(name), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return name;
    }

    public Optional<Path> find(String name) {
        if (name == null || !SAFE_NAME.matcher(name).matches()) {
            return Optional.empty();
        }
        Path path = dir.resolve(name);
        return Files.isRegularFile(path) ? Optional.of(path) : Optional.empty();
    }

    public void delete(String name) {
        find(name).ifPresent(path -> {
            try {
                Files.deleteIfExists(path);
            } catch (IOException ignored) {
                // 지우지 못한 파일은 남아 있어도 동작에 지장이 없다.
            }
        });
    }

    public static MediaType mediaType(String name) {
        String ext = name.substring(name.lastIndexOf('.') + 1);
        return MediaType.parseMediaType(EXTENSIONS.getOrDefault(ext, "application/octet-stream"));
    }

    public static String url(String name) {
        return name == null ? null : "/api/files/" + name;
    }

    /** 파일 앞부분(매직 넘버)으로 형식을 알아낸다. 확장자나 Content-Type 은 믿지 않는다. */
    static String detectExtension(byte[] h) {
        if (h.length >= 8 && (h[0] & 0xFF) == 0x89 && h[1] == 'P' && h[2] == 'N' && h[3] == 'G') {
            return "png";
        }
        if (h.length >= 3 && (h[0] & 0xFF) == 0xFF && (h[1] & 0xFF) == 0xD8 && (h[2] & 0xFF) == 0xFF) {
            return "jpg";
        }
        if (h.length >= 4 && h[0] == 'G' && h[1] == 'I' && h[2] == 'F' && h[3] == '8') {
            return "gif";
        }
        if (h.length >= 12 && h[0] == 'R' && h[1] == 'I' && h[2] == 'F' && h[3] == 'F'
                && h[8] == 'W' && h[9] == 'E' && h[10] == 'B' && h[11] == 'P') {
            return "webp";
        }
        return null;
    }
}
