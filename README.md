# 책 동아리 (가제) — 코드 베이스 뼈대

책을 읽고 등록하면 장르 점수가 쌓이고, 30점(책 2권)이 되면 그 장르 담당 부원(히로인)이 동아리에 합류하는 미연시 + 수집형 웹앱(PWA). 로비는 가로(웹, 폰 가로) 기준이고, 나머지 화면은 세로 모바일 폭으로 보여.

```
book-club-game/
├── docker-compose.yml   # 로컬 PostgreSQL 16
├── backend/             # Spring Boot 3.5 + Security(JWT) + JPA, Java 21, Gradle
└── frontend/            # React 19 + Vite + TypeScript + vite-plugin-pwa
```

## 실행

필요한 것: JDK 21, Node 20+, Docker (Postgres 용)

```bash
# 1) DB
docker compose up -d

# 2) 백엔드 (http://localhost:8080)
cd backend
./gradlew bootRun          # Windows: gradlew.bat bootRun

# 3) 프론트 (http://localhost:5173, /api 는 8080 으로 프록시)
cd frontend
npm install
npm run dev
```

브라우저 개발자도구에서 모바일 화면(예: iPhone 14)으로 보면 제일 자연스러워. PC 에서도 가운데 430px 폭으로 보여.

### Docker 없이 바로 띄워보기

```bash
cd backend
./gradlew bootRun --args='--spring.profiles.active=h2'
```
H2 메모리 DB 라 껐다 켜면 데이터가 사라져. H2 콘솔: http://localhost:8080/h2-console (JDBC URL `jdbc:h2:mem:bookclub`)

### 테스트 / 빌드

```bash
cd backend && ./gradlew test       # 단위 테스트 + 통합 테스트(H2)
cd frontend && npm run build
```

## 이미지 넣는 곳 (NovelAI 그림 교체)

`frontend/public/assets/heroines/{코드}/standing.png` 에 넣으면 끝. png 가 있으면 png, 없으면 같은 이름의 임시 svg 를 보여줘.

| 코드 | 부원 | 장르 |
|---|---|---|
| `seoha` | 윤서하 (부장, 처음부터 합류) | 문학·고전 |
| `chaerin` | 한채린 | 추리 |
| `ara` | 서아라 | SF·판타지 |
| `jiwoo` | 민지우 | 에세이·시 |
| `soeun` | 백소은 | 인문·과학 |
| `history` | (가칭) 역사예술 부원 | 역사·예술 |
| `otaku` | (가칭) 오타쿠 부원 | 만화·라노벨·웹소설 |
| `business` | (가칭) 경제경영 부원 | 경제경영·자기계발 |

- 로비에서 앉아 있는 부원은 `sitting.png` 를 찾아 (예: `heroines/chaerin/sitting.png`). 없으면 `standing` 그림으로 대체돼.
- 오타쿠 부원은 포즈가 두 개: `standing_tired.png` (로비·명부), `standing_excited.png` (대화·프로필). 없으면 `standing.png` 로 대체.
- Transparent BG 켠 세로 그림 그대로 쓰면 돼. 잠긴 부원 실루엣은 같은 그림에 CSS 필터를 씌워서 만들어서 따로 필요 없어.
- 로비 배경: `frontend/public/assets/backgrounds/library.png` 를 넣으면 CSS 로 그린 방(시안 A 나무 도서관) 대신 그 그림이 깔려. 오른쪽 책장 자리는 그대로 눌리는 영역으로 남음.
- 이름 정해지면: 백엔드 `seed/DataSeeder.java` 의 이름·성격·대사 수정. 코드(`history` 등)는 이미지 폴더 이름이라 바꾸려면 둘 다 바꿔야 해. 시드는 장르 테이블이 비어 있을 때만 들어가니까, 수정 후엔 DB 를 비우고(`docker compose down -v`) 다시 띄우기.

## API 키 넣는 곳

전부 환경변수. 안 넣으면 스텁으로 돌아가서 키 없이도 전체 흐름 확인 가능.

| 환경변수 | 기본값 | 설명 |
|---|---|---|
| `ALADIN_MODE` | `stub` | `http` 로 바꾸면 실제 알라딘 Open API 호출 |
| `ALADIN_TTB_KEY` | (빈 값) | 알라딘 TTB 키. `http` 모드에서 필수 |
| `LLM_PROVIDER` | `stub` | 지금은 stub 만 있음 (아래 참고) |
| `LLM_API_KEY`, `LLM_MODEL` | (빈 값) | LLM 붙일 때 쓸 자리 |
| `JWT_SECRET` | 개발용 값 | 운영에선 32바이트 이상 랜덤 값 필수 |
| `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` | docker-compose 값 | |
| `CORS_ALLOWED_ORIGINS` | `http://localhost:5173` | |

IntelliJ 라면 Run Configuration → Environment variables 에 넣으면 돼.

스텁 알라딘은 장르별 샘플 책 22권을 갖고 있어. "추리", "삼체", "에세이", "만화", "자기계발" 같은 걸로 검색해 봐. (ISBN 은 `979000000xxxx` 가짜 값)

### LLM 붙이는 법

`chat/llm/LlmClient` 인터페이스 구현체를 하나 만들고 `@ConditionalOnProperty(name = "llm.provider", havingValue = "gemini")` 를 붙이면 끝. `stream()` 안에서 모델 스트리밍 응답을 조각마다 `onChunk` 로 넘기고 마지막에 전체 텍스트를 반환하면 돼. 캐릭터 프롬프트는 `PromptBuilder` 에 있어.

## 화면 흐름

스플래시 → 로그인/가입 → 프롤로그(서하 "어서 와, 신입!") → 첫 책 등록 튜토리얼 → 로비

| 경로 | 화면 |
|---|---|
| `/` | 스플래시 (진행 상태 보고 다음 화면 결정) |
| `/login` | 로그인 / 가입 |
| `/prologue` | 프롤로그 (서하 첫 만남 스토리 재생) |
| `/tutorial` | 첫 책 등록 (서하 안내 말풍선) |
| `/lobby` | 로비(가로 기준, 세로도 동작): 상단바(등급·부원 수·읽은 책·설정), 메인 부원이 가운데 서서 말풍선(탭 → 대화), 합류한 다른 부원들은 소파·테이블 주변에 앉아 있음(탭 → 대화), 오른쪽 책장(누군가 80% 넘으면 반짝임) → 두 쪽 책(왼쪽 부원 명부 / 오른쪽 장르 점수, 3D 넘김) |
| `/library` | 서재: 읽은 책 / 읽을 책 |
| `/library/:id` | 책 상세 (읽을 책이면 "다 읽었어요 → 등록") |
| `/register` | 책 등록: 검색 → 선택 → 별점 + 한 줄 리뷰 → 점수 애니메이션 → (해금 시) 합류 연출 + 첫 만남 스토리 |
| `/members` | 부원 목록 (잠긴 부원은 실루엣 + 진행도) |
| `/members/:code` | 부원 프로필: 대화하기, 로비에 세우기, 첫 만남 다시 보기 |
| `/chat` | 대화할 부원 고르기 |
| `/chat/:code` | 대화 (SSE 스트리밍). "추천"이 들어간 메시지엔 추천 카드 → 읽을 책에 담기 |

MVP 에서 빠진 것: 설정, 알림, 친구 (설정 톱니는 "MVP 이후" 토스트만 띄움)

## API 요약

모두 `/api` 아래, 인증은 `Authorization: Bearer {accessToken}`.

| 그룹 | 메서드 · 경로 |
|---|---|
| 인증 | `POST /auth/signup`, `POST /auth/login`, `GET /me`, `PATCH /me/progress` |
| 책 검색 | `GET /books/search?q=` |
| 책 등록 · 서재 | `POST /books`, `POST /books/want`, `GET /books/me?status=READ\|WANT_TO_READ`, `GET /books/me/{id}` |
| 장르 점수 | `GET /genres/scores` |
| 부원 상태 | `GET /heroines`, `GET /heroines/{code}`, `PUT /heroines/main`, `POST /heroines/{code}/first-meet-seen` |
| 대화 | `GET /chat/{code}/messages`, `POST /chat/{code}/messages` (응답 `text/event-stream`: `chunk` → `recommendation`? → `done`) |

대화가 POST + SSE 라 브라우저 `EventSource` 대신 `fetch` 스트림을 직접 파싱해 (`frontend/src/api/client.ts`).

## 백엔드 패키지

```
com.bookclub.game
├── auth      JWT 발급·검증, 가입/로그인
├── user      User, /api/me, 등급 규칙(RankPolicy)
├── book      Book, UserBook(읽은 책·읽을 책, 별점·리뷰), 등록 서비스
│   └── aladin  AladinClient 인터페이스 + Stub / Http 구현
├── genre     Genre, 알라딘 카테고리 매핑, UserGenreScore, PointPolicy, GenrePointService(점수·해금)
├── heroine   Heroine(마스터), UserHeroine(해금·호감도·메인)
├── chat      ChatMessage, SSE 컨트롤러
│   └── llm     LlmClient 인터페이스 + Stub, PromptBuilder
├── seed      장르 8 + 매핑 18 + 히로인 8 시드
├── config    Security, CORS, 게임 규칙 프로퍼티, 가상 스레드 executor
└── common    예외, 공통 엔티티
```

## 임의로 정한 기본값 (바꾸고 싶으면 여기)

- **점수**: 책 1권 15점, 리뷰 보너스 0점, 해금 문턱 30점, 80% 이상이면 책장 반짝임 → `application.yml` 의 `game.*`
- **장르 매핑**: 알라딘 `categoryName` 접두사 중 가장 긴 것이 이김. "소설/시/희곡" 전체는 문학, 그 아래 추리·SF·판타지·시는 따로 뺌. 매핑 없는 카테고리(요리 등)는 점수 없이 서재에만 들어감 → `DataSeeder.seedMappings`
- **등급**: 읽은 책 0 신입, 3 정회원, 10 열혈 부원, 20 책벌레, 40 명예 부원 → `RankPolicy`
- **호감도**: 대화 한 번에 +1 (임시)
- **로비 상단 진행 막대**: 합류한 부원 수 / 전체 부원 수
- **스키마**: `ddl-auto: update`. 구조가 굳으면 Flyway 로 바꾸는 걸 추천
- **JWT**: 액세스 토큰만, 유효기간 7일. 리프레시 토큰은 아직 없음
- **같은 책 두 번 등록**: 409 (ALREADY_READ)
- **대화 기록**: 최근 20개를 LLM 컨텍스트로, 화면엔 최근 50개
- **PWA 아이콘**: 임시 SVG 하나 (`public/assets/icons/icon.svg`). 스토어급 PNG 아이콘은 나중에
- **로비 자리 배치**: `frontend/src/lib/lobbySlots.ts` 에 가로/세로 좌표를 따로 둠. 메인 1자리 + 앉는 자리 7개(부원 8명 기준). 새 로비 시안이 나오면 이 파일 값만 바꾸면 돼.
- **폰트**: Gowun Batang(제목) + Gowun Dodum(본문), 로비 시안과 같게

## 배포 (아직 안 함)

`backend/Dockerfile` 만 있어. Kamal 설정은 나중에 기존 서버에 맞춰서.
