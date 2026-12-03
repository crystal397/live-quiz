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
 * 배경 이미지와 배경 음악을 디스크(도커 볼륨)에 저장한다.
 * 파일 이름은 서버가 랜덤으로 정하고, 내용의 첫 바이트(매직 넘버)로 진짜 이미지·음악인지 확인한다.
 */
@Component
public class FileStorage {

    static final long MAX_IMAGE_BYTES = 10L * 1024 * 1024;
    static final long MAX_AUDIO_BYTES = 20L * 1024 * 1024;

    private static final Map<String, String> CONTENT_TYPES = Map.of(
            "png", "image/png", "jpg", "image/jpeg", "webp", "image/webp", "gif", "image/gif",
            "mp3", "audio/mpeg", "ogg", "audio/ogg", "wav", "audio/wav", "m4a", "audio/mp4");
    private static final Pattern SAFE_NAME = Pattern.compile("[a-f0-9]{32}\\.(png|jpg|webp|gif|mp3|ogg|wav|m4a)");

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
        return save(file, MAX_IMAGE_BYTES, "이미지는 10MB 이하만 올릴 수 있어요.",
                FileStorage::detectImage, "PNG, JPG, WEBP, GIF 이미지만 올릴 수 있어요.");
    }

    public String saveAudio(MultipartFile file) {
        return save(file, MAX_AUDIO_BYTES, "음악 파일은 20MB 이하만 올릴 수 있어요.",
                FileStorage::detectAudio, "MP3, M4A, OGG, WAV 음악 파일만 올릴 수 있어요.");
    }

    private String save(MultipartFile file, long maxBytes, String tooLarge,
                        java.util.function.Function<byte[], String> detect, String wrongType) {
        if (file == null || file.isEmpty()) {
            throw ApiException.badRequest("파일을 선택해 주세요.");
        }
        if (file.getSize() > maxBytes) {
            throw ApiException.badRequest(tooLarge);
        }
        String ext;
        try (InputStream in = file.getInputStream()) {
            ext = detect.apply(in.readNBytes(12));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        if (ext == null) {
            throw ApiException.badRequest(wrongType);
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
        return MediaType.parseMediaType(CONTENT_TYPES.getOrDefault(ext, "application/octet-stream"));
    }

    public static String url(String name) {
        return name == null ? null : "/api/files/" + name;
    }

    /** 파일 앞부분(매직 넘버)으로 이미지 형식을 알아낸다. 확장자나 Content-Type 은 믿지 않는다. */
    static String detectImage(byte[] h) {
        if (h.length >= 8 && (h[0] & 0xFF) == 0x89 && h[1] == 'P' && h[2] == 'N' && h[3] == 'G') {
            return "png";
        }
        if (h.length >= 3 && (h[0] & 0xFF) == 0xFF && (h[1] & 0xFF) == 0xD8 && (h[2] & 0xFF) == 0xFF) {
            return "jpg";
        }
        if (h.length >= 4 && h[0] == 'G' && h[1] == 'I' && h[2] == 'F' && h[3] == '8') {
            return "gif";
        }
        if (riff(h, "WEBP")) {
            return "webp";
        }
        return null;
    }

    /** 음악 형식: MP3(ID3 태그 또는 프레임 동기 비트), OGG, WAV, M4A(ftyp). */
    static String detectAudio(byte[] h) {
        if (h.length >= 3 && h[0] == 'I' && h[1] == 'D' && h[2] == '3') {
            return "mp3";
        }
        if (h.length >= 2 && (h[0] & 0xFF) == 0xFF && (h[1] & 0xE0) == 0xE0) {
            return "mp3";
        }
        if (h.length >= 4 && h[0] == 'O' && h[1] == 'g' && h[2] == 'g' && h[3] == 'S') {
            return "ogg";
        }
        if (riff(h, "WAVE")) {
            return "wav";
        }
        if (h.length >= 8 && h[4] == 'f' && h[5] == 't' && h[6] == 'y' && h[7] == 'p') {
            return "m4a";
        }
        return null;
    }

    private static boolean riff(byte[] h, String kind) {
        return h.length >= 12 && h[0] == 'R' && h[1] == 'I' && h[2] == 'F' && h[3] == 'F'
                && h[8] == kind.charAt(0) && h[9] == kind.charAt(1) && h[10] == kind.charAt(2) && h[11] == kind.charAt(3);
    }
}
