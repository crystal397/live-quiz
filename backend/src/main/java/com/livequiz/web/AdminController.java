package com.livequiz.web;

import com.livequiz.config.AdminAuth;
import com.livequiz.domain.MusicScene;
import com.livequiz.service.GameService;
import com.livequiz.service.QuizService;
import com.livequiz.web.Dto.AdminGame;
import com.livequiz.web.Dto.GameSummary;
import com.livequiz.web.Dto.LoginRequest;
import com.livequiz.web.Dto.LoginResponse;
import com.livequiz.web.Dto.OrderRequest;
import com.livequiz.web.Dto.QuestionRequest;
import com.livequiz.web.Dto.QuestionView;
import com.livequiz.web.Dto.QuizDetail;
import com.livequiz.web.Dto.QuizSummary;
import com.livequiz.web.Dto.TitleRequest;
import jakarta.validation.Valid;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** 관리자 API. /api/admin/login 을 뺀 나머지는 WebConfig 의 토큰 검사를 통과해야 한다. */
@RestController
@RequestMapping("/api/admin")
public class AdminController {

    private final AdminAuth auth;
    private final QuizService quizzes;
    private final GameService games;

    public AdminController(AdminAuth auth, QuizService quizzes, GameService games) {
        this.auth = auth;
        this.quizzes = quizzes;
        this.games = games;
    }

    @PostMapping("/login")
    public LoginResponse login(@RequestBody LoginRequest req) throws InterruptedException {
        if (!auth.checkPassword(req.password())) {
            Thread.sleep(1000); // 비밀번호를 빠르게 대입해 보는 공격을 늦춘다
            throw new ApiException(HttpStatus.UNAUTHORIZED, "비밀번호가 맞지 않아요.");
        }
        return new LoginResponse(auth.token());
    }

    // ---------- 퀴즈

    @GetMapping("/quizzes")
    public List<QuizSummary> list() {
        return quizzes.list();
    }

    @PostMapping("/quizzes")
    public QuizDetail create(@Valid @RequestBody TitleRequest req) {
        return quizzes.create(req.title());
    }

    @GetMapping("/quizzes/{id}")
    public QuizDetail detail(@PathVariable long id) {
        return quizzes.detail(id);
    }

    @PutMapping("/quizzes/{id}")
    public QuizDetail rename(@PathVariable long id, @Valid @RequestBody TitleRequest req) {
        return quizzes.rename(id, req.title());
    }

    @DeleteMapping("/quizzes/{id}")
    public ResponseEntity<Void> delete(@PathVariable long id) {
        quizzes.delete(id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping(path = "/quizzes/{id}/background", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public QuizDetail background(@PathVariable long id, @RequestParam("file") MultipartFile file) {
        return quizzes.setBackground(id, file);
    }

    @DeleteMapping("/quizzes/{id}/background")
    public QuizDetail clearBackground(@PathVariable long id) {
        return quizzes.clearBackground(id);
    }

    @PostMapping(path = "/quizzes/{id}/music/{scene}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public QuizDetail music(@PathVariable long id, @PathVariable String scene, @RequestParam("file") MultipartFile file) {
        return quizzes.setMusic(id, scene(scene), file);
    }

    @DeleteMapping("/quizzes/{id}/music/{scene}")
    public QuizDetail clearMusic(@PathVariable long id, @PathVariable String scene) {
        return quizzes.clearMusic(id, scene(scene));
    }

    private static MusicScene scene(String value) {
        try {
            return MusicScene.valueOf(value.toUpperCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw ApiException.notFound("음악 장면");
        }
    }

    @PostMapping("/quizzes/{id}/questions")
    public QuestionView addQuestion(@PathVariable long id, @Valid @RequestBody QuestionRequest req) {
        return quizzes.addQuestion(id, req);
    }

    @PutMapping("/questions/{questionId}")
    public QuestionView updateQuestion(@PathVariable long questionId, @Valid @RequestBody QuestionRequest req) {
        return quizzes.updateQuestion(questionId, req);
    }

    @DeleteMapping("/questions/{questionId}")
    public QuizDetail deleteQuestion(@PathVariable long questionId) {
        return quizzes.deleteQuestion(questionId);
    }

    @PutMapping("/quizzes/{id}/question-order")
    public QuizDetail reorder(@PathVariable long id, @Valid @RequestBody OrderRequest req) {
        return quizzes.reorder(id, req.questionIds());
    }

    // ---------- 게임

    @PostMapping("/quizzes/{id}/games")
    public GameSummary createGame(@PathVariable long id) {
        return games.create(id);
    }

    @GetMapping("/games/{gameId}")
    public AdminGame game(@PathVariable long gameId) {
        return games.adminGame(gameId);
    }

    @PostMapping("/games/{gameId}/next")
    public AdminGame next(@PathVariable long gameId) {
        games.next(gameId);
        return games.adminGame(gameId);
    }

    @PostMapping("/games/{gameId}/finish")
    public AdminGame finish(@PathVariable long gameId) {
        games.finish(gameId);
        return games.adminGame(gameId);
    }

    @DeleteMapping("/games/{gameId}")
    public ResponseEntity<Void> deleteGame(@PathVariable long gameId) {
        games.delete(gameId);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/players/{playerId}")
    public ResponseEntity<Void> kick(@PathVariable long playerId) {
        games.kick(playerId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/games/{gameId}/export.csv")
    public ResponseEntity<byte[]> export(@PathVariable long gameId) {
        byte[] body = games.exportCsv(gameId).getBytes(StandardCharsets.UTF_8);
        String filename = "live-quiz-" + games.adminGame(gameId).screen().code() + ".csv";
        return ResponseEntity.ok()
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(filename, StandardCharsets.UTF_8).build().toString())
                .body(body);
    }
}
