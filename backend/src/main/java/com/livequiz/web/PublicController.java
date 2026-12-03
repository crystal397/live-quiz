package com.livequiz.web;

import com.livequiz.service.FileStorage;
import com.livequiz.service.GameService;
import com.livequiz.service.LiveRegistry;
import com.livequiz.web.Dto.AnswerRequest;
import com.livequiz.web.Dto.JoinRequest;
import com.livequiz.web.Dto.JoinResponse;
import com.livequiz.web.Dto.MyAnswer;
import com.livequiz.web.Dto.PlayerState;
import com.livequiz.web.Dto.ScreenState;
import jakarta.validation.Valid;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 로그인 없이 쓰는 API: 참가자 휴대폰, 큰 화면(프로젝터), 배경 이미지. */
@RestController
public class PublicController {

    private final GameService games;
    private final LiveRegistry live;
    private final FileStorage files;

    public PublicController(GameService games, LiveRegistry live, FileStorage files) {
        this.games = games;
        this.live = live;
        this.files = files;
    }

    /** 휴대폰이 1초마다 부른다. v 가 지금 버전과 같으면 바뀐 게 없으니 204(내용 없음)만 돌려준다. */
    @GetMapping("/api/g/{code}/state")
    public ResponseEntity<PlayerState> state(@PathVariable String code,
                                             @RequestParam(defaultValue = "-1") long v,
                                             @RequestParam(required = false) String key) {
        long gameId = games.gameIdForCode(code);
        long version = live.version(gameId);
        if (v == version) {
            return ResponseEntity.noContent().build();
        }
        return ResponseEntity.ok(games.playerState(gameId, key, version));
    }

    @PostMapping("/api/g/{code}/join")
    public JoinResponse join(@PathVariable String code, @Valid @RequestBody JoinRequest req) {
        return games.join(games.gameIdForCode(code), req);
    }

    @PostMapping("/api/g/{code}/answer")
    public MyAnswer answer(@PathVariable String code, @Valid @RequestBody AnswerRequest req) {
        Instant receivedAt = Instant.now(); // 점수는 도착 시각 기준
        return games.answer(games.gameIdForCode(code), req, receivedAt);
    }

    /** 큰 화면. 화면에 이미 보이는 내용뿐이라 로그인 없이 읽을 수 있다. 정답은 공개 단계에서만 들어 있다. */
    @GetMapping("/api/g/{code}/screen")
    public ScreenState screen(@PathVariable String code) {
        return games.screen(games.gameIdForCode(code));
    }

    @GetMapping("/api/files/{name}")
    public ResponseEntity<Resource> file(@PathVariable String name) {
        Path path = files.find(name).orElseThrow(() -> ApiException.notFound("이미지"));
        return ResponseEntity.ok()
                .contentType(FileStorage.mediaType(name))
                .cacheControl(CacheControl.maxAge(Duration.ofDays(30)).cachePublic())
                .header("X-Content-Type-Options", "nosniff")
                .body(new FileSystemResource(path));
    }
}
