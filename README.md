# Live Quiz

행사장에서 참가자가 QR을 찍고 닉네임으로 들어와, 큰 화면의 문제를 휴대폰으로 빨리 맞히는 **실시간 퀴즈 게임**입니다.
빨리 맞힐수록 점수가 높고, 문제마다 정답 공개와 순위 발표, 마지막에는 시상대가 나옵니다.

- 참가자: 앱 설치·회원가입 없이 QR → 닉네임 → 보기 버튼
- 큰 화면: 입장 화면(QR·닉네임) → 준비 카운트다운 → 문제와 타이머 → 정답 공개 → 순위 → 시상대
- 운영자: 퀴즈·문제 편집, 게임 진행, 부적절한 닉네임 내보내기, 결과 CSV
- 소리(큰 화면에서만): 장면별 배경 음악 + 카운트다운·정답·드럼롤 효과음. 기본 곡은 출처 표시 조건(CC BY)의 무료 음원이고, 장면별로 직접 올린 파일로 바꿀 수 있음 → [MUSIC_CREDITS.md](MUSIC_CREDITS.md)

행사 당일 맥북에서 실행하는 방법은 **[docs/행사당일-실행안내.md](docs/행사당일-실행안내.md)** 를 보세요.
같은 구조의 의견 수집 앱은 [live-poll](https://github.com/crystal397/live-poll) 입니다.

## 화면

| 주소 | 누가 | 내용 |
|---|---|---|
| `/` | 참가자 | 참가 코드 6자리 입력 |
| `/p/{코드}` | 참가자 | QR로 바로 들어오는 게임 화면 |
| `/screen/{코드}` | 프로젝터 | 큰 화면. 관리자로 로그인한 브라우저에서 `→`/`스페이스`/`PageDown` 으로 진행, `F` 전체화면, `M` 음소거 |
| `/admin` | 운영자 | 퀴즈 목록 → 문제 편집 → "새 게임 시작" → 진행 화면 |

## 게임 규칙

| 항목 | 내용 |
|---|---|
| 문제 유형 | 객관식(보기 2~4개, 정답 여러 개 가능), O/X |
| 제한시간 | 문제마다 5~120초 |
| 점수 | 정답이면 **500~1000점**: 보기가 열리자마자 맞히면 1000점, 제한시간 끝에 맞히면 500점. 오답·무응답은 0점 |
| 진행 | 진행자가 "다음"을 누를 때마다 문제 → 정답 공개 → 순위 → 다음 문제. 모두 답하거나 시간이 끝나면 자동으로 정답 공개 |
| 순위 | 같은 점수는 같은 등수 (1, 2, 2, 4 …) |
| 게임 | 같은 퀴즈로 게임을 여러 번 열 수 있음 (리허설용, 본 게임용). 게임마다 참가 코드가 새로 생김 |

## 구성

```
브라우저 ──▶ frontend (nginx :80, React 빌드 파일)
                 └─ /api/** ──▶ backend (Spring Boot :8080) ──▶ db (PostgreSQL 16)
                                     └─ 배경 이미지: uploads 볼륨
```

| 폴더 | 기술 |
|---|---|
| `backend/` | Java 17, Spring Boot 4, Spring Data JPA, Flyway, PostgreSQL |
| `frontend/` | React 19, TypeScript, Vite, React Router, qrcode.react |
| `docker-compose.yml` | db + backend + frontend 3개 컨테이너 |

### 왜 이렇게 만들었나

- **폴링(polling)**: 휴대폰과 큰 화면이 1초마다 서버에 상태를 묻습니다. 행사 당일 쓰는 Cloudflare 무료 터널이 SSE를 지원하지 않고
  동시 요청을 200개로 제한하기 때문입니다. 단계가 바뀔 때만 버전 번호가 올라가서, 바뀐 게 없으면 서버는 DB를 읽지 않고 `204`만 돌려줍니다.
- **공정한 출발 (준비 카운트다운 5초)**: 폴링은 휴대폰마다 최대 1초씩 늦게 소식을 받습니다. 그래서 문제를 띄운 뒤 5초 동안 큰 화면에 문제만 보여 주고,
  그사이 모든 휴대폰이 문제를 받아 둡니다. 보기 버튼은 **서버 시계 기준**으로 같은 순간에 열립니다(휴대폰 시계 차이는 서버 시각으로 보정).
- **점수는 서버가 잰 시간으로**: 답이 서버에 도착한 시각 − 보기가 열린 시각. 휴대폰이 보낸 시간은 믿지 않습니다.
- **동시에 85명이 답해도 꼬이지 않게**: 게임 하나의 상태 변경(단계 이동, 답 제출)은 잠금(lock)을 잡고 하나씩 처리합니다.
  같은 사람이 한 문제에 두 번 답하는 것은 DB의 UNIQUE 제약으로도 막습니다.
- **정답이 미리 새지 않게**: 정답 정보는 정답 공개 단계에서만 화면·휴대폰으로 보냅니다. 문제 진행 중에는 휴대폰에 보이는 점수·등수도 이번 문제 점수를 빼고 계산합니다.

## 개발 환경에서 실행 (Docker 없이)

JDK 17, Node 20 이상이 필요합니다. DB는 메모리 DB(H2)를 씁니다. 관리자 비밀번호는 `admin` 입니다.

```bash
# 터미널 1: 백엔드 (http://localhost:8080)
cd backend
./gradlew bootRun --args='--spring.profiles.active=local'

# 터미널 2: 프론트엔드 (http://localhost:5173, /api 는 8080 으로 전달)
cd frontend
npm install
npm run dev
```

### 휴대폰으로 QR 테스트하기 (Docker 없이)

개발 서버는 이 PC 안에서만 열리므로, 휴대폰으로 QR을 찍어 보려면 빌드한 화면을 띄우고 Cloudflare 터널을 연결합니다.
[cloudflared](https://github.com/cloudflare/cloudflared/releases) 실행 파일 하나만 있으면 되고 설치는 필요 없습니다.

```bash
cd frontend
npm run build
npx vite preview                                   # http://localhost:5173 (빌드 결과 + /api 전달)
cloudflared tunnel --url http://localhost:5173     # 다른 터미널. https://○○○.trycloudflare.com 주소가 나옴
```

PC 에서 터널 주소의 `/admin` 으로 들어가 큰 화면을 열면 QR 이 그 주소로 만들어집니다.
live-poll 과 live-quiz 를 동시에 띄울 때는 한쪽 백엔드를 다른 포트로 바꾸고 화면 서버에 알려 줍니다:
`./gradlew bootRun --args="--spring.profiles.active=local --server.port=8081"` + `API_PORT=8081 npx vite preview --port 5174`.

## 테스트

```bash
cd backend && ./gradlew test      # 점수·순위 단위 테스트 + 게임 전체 흐름(H2, 실제 PostgreSQL 16 각각) + 시간 초과 자동 공개
cd frontend && npm run build      # 타입 검사 + 빌드
```

## API 요약

| 메서드 | 경로 | 설명 |
|---|---|---|
| GET | `/api/g/{code}/state?v=&key=` | 참가자 상태 (버전이 같으면 204) |
| POST | `/api/g/{code}/join` | `{nickname, playerKey?}` → `{playerKey, nickname}` |
| POST | `/api/g/{code}/answer` | `{playerKey, questionIndex, optionIndex}` |
| GET | `/api/g/{code}/screen` | 큰 화면 상태 (정답은 공개 단계에서만) |
| POST | `/api/admin/login` | `{password}` → `{token}` |
| POST | `/api/admin/games/{id}/next` | 다음 단계로 |
| * | `/api/admin/**` | `Authorization: Bearer {token}` 필요 |
