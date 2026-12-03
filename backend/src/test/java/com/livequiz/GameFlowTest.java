package com.livequiz;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItems;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** 퀴즈 만들기 → 게임 열기 → 입장 → 문제 → 정답 공개 → 순위 → 시상대 까지 전체 흐름. 준비 시간은 0초로. */
@SpringBootTest(properties = "app.ready-ms=0")
@AutoConfigureMockMvc
@ActiveProfiles("local")
class GameFlowTest {

    private static final String CHOICE = "{'type':'CHOICE','title':'1년은 약 몇 주일까요?','timeLimit':20,"
            + "'options':[{'label':'48주','correct':false},{'label':'52주','correct':true},{'label':'56주','correct':false},{'label':'60주','correct':false}]}";
    private static final String OX = "{'type':'TRUE_FALSE','title':'2026년은 윤년이다','timeLimit':10,"
            + "'options':[{'label':'O','correct':false},{'label':'X','correct':true}]}";

    @Autowired
    MockMvc mvc;

    private String token() throws Exception {
        String body = mvc.perform(post("/api/admin/login").contentType(MediaType.APPLICATION_JSON).content("{\"password\":\"admin\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.token");
    }

    private MockHttpServletRequestBuilder admin(MockHttpServletRequestBuilder req, String token) {
        return req.header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON);
    }

    private static String json(String singleQuoted) {
        return singleQuoted.replace('\'', '"');
    }

    private String body(MockHttpServletRequestBuilder req) throws Exception {
        return mvc.perform(req).andReturn().getResponse().getContentAsString();
    }

    private int newQuiz(String token) throws Exception {
        int quizId = JsonPath.read(body(admin(post("/api/admin/quizzes"), token).content(json("{'title':'연말 상식 퀴즈'}"))), "$.id");
        mvc.perform(admin(post("/api/admin/quizzes/" + quizId + "/questions"), token).content(json(CHOICE))).andExpect(status().isOk());
        mvc.perform(admin(post("/api/admin/quizzes/" + quizId + "/questions"), token).content(json(OX))).andExpect(status().isOk());
        return quizId;
    }

    private String join(String code, String nickname) throws Exception {
        String res = mvc.perform(post("/api/g/" + code + "/join").contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'nickname':'" + nickname + "'}")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(res, "$.playerKey");
    }

    private org.springframework.test.web.servlet.ResultActions answer(String code, String key, int q, int option) throws Exception {
        return mvc.perform(post("/api/g/" + code + "/answer").contentType(MediaType.APPLICATION_JSON)
                .content(json("{'playerKey':'" + key + "','questionIndex':" + q + ",'optionIndex':" + option + "}")));
    }

    @Test
    void 정답이_없는_문제는_만들_수_없다() throws Exception {
        String token = token();
        int quizId = JsonPath.read(body(admin(post("/api/admin/quizzes"), token).content(json("{'title':'t'}"))), "$.id");
        mvc.perform(admin(post("/api/admin/quizzes/" + quizId + "/questions"), token)
                        .content(json("{'type':'CHOICE','title':'q','timeLimit':20,'options':[{'label':'a','correct':false},{'label':'b','correct':false}]}")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("정답 보기를 하나 이상 골라 주세요."));
        // 문제 없이 게임을 열 수 없다
        mvc.perform(admin(post("/api/admin/quizzes/" + quizId + "/games"), token)).andExpect(status().isBadRequest());
    }

    @Test
    void 게임_전체_흐름() throws Exception {
        String token = token();
        int quizId = newQuiz(token);
        String game = body(admin(post("/api/admin/quizzes/" + quizId + "/games"), token));
        int gameId = JsonPath.read(game, "$.id");
        String code = JsonPath.read(game, "$.code");

        // 1. 입장. 같은 닉네임(띄어쓰기만 다른 것 포함)은 안 된다. 새로고침하면 같은 사람으로 이어진다.
        String minsu = join(code, "민수");
        String jiyoung = join(code, "지영");
        mvc.perform(post("/api/g/" + code + "/join").contentType(MediaType.APPLICATION_JSON).content(json("{'nickname':'민 수'}")))
                .andExpect(status().isConflict());
        mvc.perform(post("/api/g/" + code + "/join").contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'nickname':'아무거나','playerKey':'" + minsu + "'}")))
                .andExpect(jsonPath("$.nickname").value("민수"));
        mvc.perform(get("/api/g/" + code + "/screen"))
                .andExpect(jsonPath("$.phase").value("LOBBY"))
                .andExpect(jsonPath("$.nicknames", hasItems("민수", "지영")));

        // 2. 첫 문제. 화면과 휴대폰 어디에도 정답은 없다.
        mvc.perform(admin(post("/api/admin/games/" + gameId + "/next"), token)).andExpect(status().isOk());
        mvc.perform(get("/api/g/" + code + "/screen"))
                .andExpect(jsonPath("$.phase").value("QUESTION"))
                .andExpect(jsonPath("$.question.title").value("1년은 약 몇 주일까요?"))
                .andExpect(jsonPath("$.correctIndexes").doesNotExist());
        String state = body(get("/api/g/" + code + "/state").param("key", minsu));
        assertThat(state).doesNotContain("\"correct\":true");

        // 3. 답하기. 두 번은 안 된다. 정답 공개 전에는 점수가 그대로 보인다.
        answer(code, minsu, 0, 1).andExpect(status().isOk());
        answer(code, minsu, 0, 2).andExpect(status().isConflict());
        mvc.perform(get("/api/g/" + code + "/state").param("key", minsu))
                .andExpect(jsonPath("$.me.score").value(0))
                .andExpect(jsonPath("$.myAnswer.optionIndex").value(1))
                .andExpect(jsonPath("$.myAnswer.correct").doesNotExist());

        // 4. 마지막 사람이 답하면 시간을 기다리지 않고 바로 정답 공개
        answer(code, jiyoung, 0, 0).andExpect(status().isOk());
        mvc.perform(get("/api/g/" + code + "/screen"))
                .andExpect(jsonPath("$.phase").value("REVEAL"))
                .andExpect(jsonPath("$.counts[0]").value(1))
                .andExpect(jsonPath("$.counts[1]").value(1))
                .andExpect(jsonPath("$.correctIndexes[0]").value(1));
        String mine = body(get("/api/g/" + code + "/state").param("key", minsu));
        assertThat((Boolean) JsonPath.read(mine, "$.myAnswer.correct")).isTrue();
        int points = JsonPath.read(mine, "$.myAnswer.points");
        assertThat(points).isBetween(500, 1000);
        assertThat((Integer) JsonPath.read(mine, "$.me.rank")).isEqualTo(1);
        mvc.perform(get("/api/g/" + code + "/state").param("key", jiyoung))
                .andExpect(jsonPath("$.myAnswer.correct").value(false))
                .andExpect(jsonPath("$.myAnswer.points").value(0))
                .andExpect(jsonPath("$.me.rank").value(2));

        // 5. 순위표
        mvc.perform(admin(post("/api/admin/games/" + gameId + "/next"), token));
        mvc.perform(get("/api/g/" + code + "/screen"))
                .andExpect(jsonPath("$.phase").value("LEADERBOARD"))
                .andExpect(jsonPath("$.leaderboard[0].nickname").value("민수"))
                .andExpect(jsonPath("$.leaderboard[0].score").value(points));

        // 6. 두 번째 문제. 지난 문제 번호로 낸 답은 거절. 아무도 안 내도 진행자가 마감할 수 있다.
        mvc.perform(admin(post("/api/admin/games/" + gameId + "/next"), token));
        answer(code, jiyoung, 0, 1).andExpect(status().isConflict());
        int firstQuestionId = JsonPath.read(body(admin(get("/api/admin/quizzes/" + quizId), token)), "$.questions[0].id");
        mvc.perform(admin(put("/api/admin/questions/" + firstQuestionId), token).content(json(OX))).andExpect(status().isConflict()); // 진행 중 수정 금지
        mvc.perform(admin(post("/api/admin/games/" + gameId + "/next"), token));
        mvc.perform(get("/api/g/" + code + "/screen")).andExpect(jsonPath("$.phase").value("REVEAL"));

        // 7. 마지막 문제 뒤 "다음" → 시상대
        mvc.perform(admin(post("/api/admin/games/" + gameId + "/next"), token));
        mvc.perform(get("/api/g/" + code + "/screen"))
                .andExpect(jsonPath("$.phase").value("FINISHED"))
                .andExpect(jsonPath("$.leaderboard.length()").value(2));

        // 8. CSV
        mvc.perform(admin(get("/api/admin/games/" + gameId + "/export.csv"), token))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("\"민수\"," + points + ",1,O(" + points + "),-")));

        // 9. 내보내기(kick) → 그 휴대폰은 다시 입장해야 한다
        String adminGame = body(admin(get("/api/admin/games/" + gameId), token));
        int jiyoungId = JsonPath.read(adminGame, "$.players[1].id");
        mvc.perform(admin(delete("/api/admin/players/" + jiyoungId), token)).andExpect(status().isNoContent());
        mvc.perform(get("/api/g/" + code + "/state").param("key", jiyoung)).andExpect(jsonPath("$.me").doesNotExist());
    }

    @Test
    void 제한시간이_끝나면_자동으로_정답_공개() throws Exception {
        String token = token();
        int quizId = JsonPath.read(body(admin(post("/api/admin/quizzes"), token).content(json("{'title':'t'}"))), "$.id");
        mvc.perform(admin(post("/api/admin/quizzes/" + quizId + "/questions"), token)
                .content(json(OX.replace("'timeLimit':10", "'timeLimit':5")))).andExpect(status().isOk());
        String game = body(admin(post("/api/admin/quizzes/" + quizId + "/games"), token));
        int gameId = JsonPath.read(game, "$.id");
        String code = JsonPath.read(game, "$.code");
        join(code, "혼자");
        mvc.perform(admin(post("/api/admin/games/" + gameId + "/next"), token));

        String phase = "QUESTION";
        for (int i = 0; i < 40 && phase.equals("QUESTION"); i++) { // 최대 8초 기다림
            Thread.sleep(200);
            phase = JsonPath.read(body(get("/api/g/" + code + "/screen")), "$.phase");
        }
        assertThat(phase).isEqualTo("REVEAL");
    }

    @Test
    void 바뀐_게_없으면_204() throws Exception {
        String token = token();
        int quizId = newQuiz(token);
        String game = body(admin(post("/api/admin/quizzes/" + quizId + "/games"), token));
        String code = JsonPath.read(game, "$.code");
        long version = ((Number) JsonPath.read(body(get("/api/g/" + code + "/state")), "$.version")).longValue();
        mvc.perform(get("/api/g/" + code + "/state").param("v", String.valueOf(version))).andExpect(status().isNoContent());
    }

    @Test
    void 장면별_음악을_올리면_큰_화면에_주소가_나온다() throws Exception {
        String token = token();
        int quizId = newQuiz(token);
        mvc.perform(multipart("/api/admin/quizzes/" + quizId + "/music/podium")
                        .file(new MockMultipartFile("file", "x.mp3", "audio/mpeg", "<svg/>".getBytes()))
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest());
        byte[] ogg = {'O', 'g', 'g', 'S', 0, 2, 0, 0, 0, 0, 0, 0};
        String detail = mvc.perform(multipart("/api/admin/quizzes/" + quizId + "/music/podium")
                        .file(new MockMultipartFile("file", "win.ogg", "audio/ogg", ogg))
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String url = JsonPath.read(detail, "$.music.podium");
        assertThat(url).endsWith(".ogg");

        String game = body(admin(post("/api/admin/quizzes/" + quizId + "/games"), token));
        String code = JsonPath.read(game, "$.code");
        mvc.perform(get("/api/g/" + code + "/screen"))
                .andExpect(jsonPath("$.music.podium").value(url))
                .andExpect(jsonPath("$.music.lobby").doesNotExist());
        mvc.perform(get(url)).andExpect(status().isOk()).andExpect(content().contentType("audio/ogg"));
    }
}
