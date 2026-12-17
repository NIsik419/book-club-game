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
# 프론트 포트가 5173 이 아니면: ./gradlew bootRun --args="--spring.profiles.active=dev"  (localhost 모든 포트 CORS 허용)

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
- 이름 정해지면: 백엔드 `seed/DataSeeder.java` 의 이름·성격·로비 대사 수정 (프롤로그·튜토리얼·첫 만남 대사는 `frontend/src/scripts/` JSON). 코드(`history` 등)는 이미지 폴더 이름이라 바꾸려면 둘 다 바꿔야 해. 시드는 장르 테이블이 비어 있을 때만 들어가니까, 수정 후엔 DB 를 비우고(`docker compose down -v`) 다시 띄우기.

### PNG → WebP 일괄 변환 (`npm run art`)

새 히로인 일러스트나 스토리 배경 PNG를 폴더에 모아 두고 아래처럼 실행하면 WebP(알파 유지, quality 85)로 변환해서 알맞은 폴더에 넣어 줘:

```bash
cd frontend
npm run art -- <PNG_폴더_경로>
# 이미 있는 파일을 덮어쓸 때
npm run art -- <PNG_폴더_경로> --force
```

- **파일 이름 규칙**:
  - 히로인 그림: `<heroineId>_<name>.png` (예: `seoha_standing_shy.png`, `ara_cg_unlock.png`) → `frontend/public/assets/heroines/<heroineId>/<name>.webp`
  - 스토리/로비 배경: `bg_<name>.png` (예: `bg_clubroom_day.png`) → `frontend/public/assets/backgrounds/<name>.webp`
  - 허용 `heroineId`: `seoha`, `chaerin`, `ara`, `jiwoo`, `soeun`, `history`, `otaku`, `business` (그 외 ID는 거부)
- 기존 파일이 있으면 `--force` 없이 덮어쓰지 않아. 브라우저는 아트 파일을 하루(`max-age=86400`) 캐시하므로 교체한 그림은 폰에서 최대 하루 뒤에 보일 수 있어.

## API 키 넣는 곳

전부 환경변수. 안 넣으면 스텁으로 돌아가서 키 없이도 전체 흐름 확인 가능.

| 환경변수 | 기본값 | 설명 |
|---|---|---|
| `BOOK_PROVIDER` | `stub` | `kakao` 로 바꾸면 카카오 책 검색 (알라딘 Open API 는 닫혀서 제거) |
| `KAKAO_REST_KEY` | (빈 값) | 카카오 REST API 키. `kakao` 모드에서 필수 |
| `LIBRARY_PROVIDER` | `stub` | `data4library` 로 바꾸면 도서관 정보나루 호출 (인기대출·추천·장르 보완) |
| `LIBRARY_API_KEY` | (빈 값) | 정보나루 인증키(`authKey`). `data4library` 모드에서 필수 |
| `RECOMMEND_POPULAR_RATIO` | `0.25` | 추천 중 "요즘 인기"(인기대출)를 쓰는 비율. 열 번에 두세 번 |
| `LLM_PROVIDER` | `auto` | `auto`: `LLM_API_KEY` 가 있으면 Gemini, 없으면 stub / `gemini`: 키 없으면 경고 후 stub / `stub`: 고정 답장 (아래 참고) |
| `LLM_API_KEY` | (빈 값) | Google AI Studio **무료 티어** 키. 환경변수/`.env` 로만 넣는다 |
| `LLM_MODEL` | `gemini-3.5-flash-lite` | |
| `BOOK_CARD_SOURCE` | `wikipedia` | 독후감 답장에 붙일 책 줄거리·인물 카드의 출처. `none` 이면 조회 안 함 |
| `JWT_SECRET` | 개발용 값 | 운영에선 32바이트 이상 랜덤 값 필수 |
| `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` | docker-compose 값 | |
| `CORS_ALLOWED_ORIGINS` | `http://localhost:5173,http://localhost:4173` | 쉼표로 여러 개, `https://*.xxx.pages.dev` 같은 패턴도 됨 |

키는 `backend/.env` 에 `KEY=값` 으로 적어도 돼 (`application.yml` 이 `optional:file:.env[.properties]` 로 읽음). `backend/.env.example` 을 복사해서 쓰고, `.env` 는 `.gitignore` 에 있어서 커밋되지 않아. 키를 로그·커밋·채팅에 붙여 넣지 말 것. 외부 도서 API 호출이 실패해도 예외 메시지엔 URL·키를 안 싣도록 해 뒀어 (정보나루는 키가 쿼리스트링이라 특히 중요). 테스트는 `.env` 가 있어도 항상 stub 으로 돌아.

IntelliJ 라면 Run Configuration → Environment variables 에 넣어도 돼.

스텁 도서 검색은 장르별 샘플 책 22권을 갖고 있어. "추리", "삼체", "에세이", "만화", "자기계발" 같은 걸로 검색해 봐. (ISBN 은 `979000000xxxx` 가짜 값)

### 도서 API (카카오 + 도서관 정보나루)

| 용도 | 쓰는 곳 | 코드 |
|---|---|---|
| 검색·표지·소개글 | 카카오 책 검색 `GET https://dapi.kakao.com/v3/search/book` (`Authorization: KakaoAK {키}`) | `book/client/KakaoBookClient` (공통 인터페이스 `BookSearchClient`) |
| 인기대출 "요즘 인기" 칸 | 정보나루 `loanItemSrch` | `book/library/HttpLibraryClient.popularLoans`, `PopularRecommendPolicy` |
| 취향 추천 후보 | 정보나루 `recommandList` (`type=mania`, 4점 이상 준 책 최대 5권) + 장르별 1년 인기대출 풀 + 카카오 키워드 | `recommend/RecommendationService` |
| 장르 보완 | 정보나루 `srchDtlList`(KDC·책소개), `keywordList` | `genre/BookGenreResolver` |

- **표지는 카카오 `thumbnail` 만 쓴다.** 정보나루 `bookImageURL` 은 비영리 화면 표시만 허용되고 저장·재배포·AI 입력이 금지라서 코드(`LibraryBook` 등)에서 아예 받지 않는다.
- **장르 보완 순서** (카카오엔 카테고리가 없음): ① 카테고리 문자열이 있으면(스텁) 기존 접두사 매핑 → ② 책을 **등록할 때만** 정보나루 상세의 KDC 분류로 큰 갈래(시·수필, 경제경영, 역사·예술, 인문·과학, 소설=문학) 결정 → ③ 소설이면 책소개·키워드로 추리·SF·판타지·만화로 세분화(`KeywordGenreClassifier`) → ④ 정보나루가 꺼져 있거나 실패하면 제목·카카오 소개글 키워드만. 검색 목록 화면은 호출을 아끼려고 ④만 쓰기 때문에 등록 후 장르와 다를 수 있어.
- KDC 번호 → 장르 규칙(`KdcGenreMapper`)과 키워드 목록은 제안값이야. 실제 데이터 몇십 권으로 점검하고 고쳐 줘.

- **정보나루가 실패해도 게임은 계속 간다.** 키 승인 전(`vitalizationErr`)·틀린 키처럼 HTTP 200 에 오류를 담아 오는 응답(`error`·`errCode`·`errMsg` 등 필드), HTTP 오류, 시간 초과(연결 2초·읽기 4초, 재시도 1번), 빈 응답, JSON 이 아닌 응답은 `HttpLibraryClient` 가 경고 로그 한 줄(키·URL 없음)을 남기고 `BookApiException` 으로 바꾼다. "요즘 인기" 칸은 건너뛰고 카카오 검색 추천으로, 등록 때 장르 보완은 제목·소개글 키워드 판별로 넘어간다. `LIBRARY_PROVIDER=data4library` 인데 키가 비어 있어도 기동은 하고(경고 한 번) 정보나루만 안 부른다.

### 추천 알고리즘 (`GET /api/recommendations`, 10권)

- **"요즘 인기" 2~3칸** (`RECOMMEND_POPULAR_MIN`/`MAX`): 상위 장르 KDC 의 최근 30일 인기대출. 이 책들은 취향 칸 후보에서 아예 뺀다. 2·5·8번째 자리에 섞음.
- **취향 칸 7~8칸**: 장르 점수 비율로 칸 배분(`SlotAllocator`, 한 장르 최대 4칸). 장르마다 후보 = ① 그 장르에서 4점 이상 준 책의 정보나루 마니아 추천 ② 장르 KDC 1년 인기대출 1~300위 ③ 카카오 키워드 검색.
- **점수** (`RecommendationRanker`): 0.35 취향 + 0.25 품질 + 0.20 덜 메이저함 + 0.10 작가 취향 + 0.10 신간(문학은 0). 인기대출 상위 10% 는 메가 베스트셀러로 제외, 20~70% 구간이 덜 메이저함 1.0. 같은 작가·시리즈는 한 번만, 상위 10개에서 점수 비례 무작위.
- 바깥 호출은 동시에 하고 전체 5초 안에 온 것만 써. 캐시: 인기대출 6시간, 마니아·키워드 24시간, 유저 결과 10분. 정보나루가 다 실패해도 카카오로 채우고, 연속 3번 실패하면 90초 동안 안 불러.
- 최근 30일 안에 추천한 책과 성인 표시가 있는 책은 빼 (`NOTES-claude2.md`).
- 실제 응답 모양 확인: `LIBRARY_PROVIDER=data4library` + `LIBRARY_API_KEY` 를 `.env` 에 두고 `./gradlew bootRun --args="--library.probe=true"`. 키는 `***` 로 가려서 응답 구조만 출력하고 끝남.

**아직 확인 못 한 것 (정보나루 매뉴얼 v20260620 요약 기준으로만 작성함)**
- 응답 JSON 의 정확한 최상위 구조. `response.docs[].doc{…}`(인기대출), `docs[].book{…}`(추천)로 짜 놓고, 구조가 달라도 읽히게 느슨하게 파싱함. `format=json` 이 모든 API 에서 되는지도 실제 호출로 확인 필요.
- `srchDtlList`·`keywordList` 응답 필드명 (`class_no`, `class_nm`, `description`, `word`, `weight` 는 이름만 믿고 트리에서 찾는 방식).
- `loanItemSrch` 의 `kdc`·`dtl_kdc`·`age`·`pageSize`·`pageNo` 허용 값과 `pageSize` 상한(매뉴얼 요약엔 최대 5000건).
- 일일 호출 한도, 이용약관의 출처 표기 조건, https 지원 여부(매뉴얼은 `http://data4library.kr/api/` 라서 키가 평문으로 나감 → https 가 되면 `LIBRARY_BASE_URL` 로 바꿀 것).
- 카카오는 `contents`(소개글)를 앞부분만 잘라서 주고, `isbn` 필드가 "ISBN10 ISBN13" 이라 13자리만 골라 쓴다. ISBN13 이 없는 책은 검색 결과에서 빠진다.
- 이번엔 실제 키로 호출해 보지 못함. 응답 파싱은 샘플 JSON 단위 테스트로만 확인했어.

### LLM (Gemini 무료 티어)

- `GeminiLlmClient`: 채팅은 `streamGenerateContent`(SSE) 로 조각을 그대로 흘리고, 독후감 답장은 JSON 스키마를 건 `generateContent` 한 번. 키는 `x-goog-api-key` 헤더로만 보내고 로그·예외 메시지에 넣지 않는다.
- 무료 티어(분당 15회) 보호: 호출 **시작 간격 5초 이상**(설정해도 5초 밑으론 안 내려감). 429 면 응답의 `retryDelay` 만큼 기다렸다 재시도, 일일 한도(`PerDay`)면 바로 포기. 503(과부하) 도 5·10·20초 백오프로 재시도. 끝내 실패하면 독후감은 고정 답장(`FALLBACK`)으로 대체되고, 선택 전이면 같은 책의 독후감을 다시 쓸 수 있다(새 답장이 옛 것을 교체).
- 말투: `v2-prompts.md` 의 페르소나 블록을 `resources/llm/persona/{code}.txt`, 답장 규칙 v2 를 `resources/llm/reflection-template.txt` 로 옮겨 `PromptBuilder` 가 쓴다. **v2-prompts.md 의 말투 시트를 고치면 persona 파일도 같이 고칠 것** (`PromptBuilderTest` 가 두 쪽이 같은지 확인). 말투 시트가 없는 부원(가칭 3명)은 `Heroine.personality` 로 대신한다. 길이 규칙은 v3 에서 완화한 값(줄 120자·합 320자·선택지 30자·물음표 2개)을 썼다.
- 책 내용: `book/card/BookCardSource` 인터페이스. 기본 `WikipediaBookCardSource` 가 한국어 위키백과에서 줄거리·등장인물 섹션을 잘라(개요 250자·줄거리 600자·인물 400자) 프롬프트의 `<book_card>` 에 붙인다. 못 찾으면 서점 소개글만, 그것도 없으면 `confidence: low` 로 "안 읽었다고 솔직히 말하기" 규칙이 걸린다. 정보나루 데이터(`bookImageURL` 포함)는 DB 저장도 프롬프트 입력도 하지 않는다. 다른 소스를 쓰려면 `BookCardSource` 구현체를 만들고 `book-card.source` 로 고르면 된다.
- 독후감 답장의 LLM 호출은 DB 트랜잭션 밖에서 한다(검증 → LLM → 저장 세 단계). 호출 간격 때문에 몇 초~1분 걸릴 수 있어서 커넥션을 붙잡지 않게 하려는 것.
- 테스트는 `application-test.yml` 이 `llm.provider=stub`, `book-card.source=none` 으로 고정해서 키가 환경에 있어도 외부 호출을 하지 않는다.

## 화면 흐름

스플래시 → 로그인/가입 → 프롤로그(서하 "어서 와, 신입!") → 첫 책 등록 튜토리얼 → 로비

| 경로 | 화면 |
|---|---|
| `/` | 스플래시 (진행 상태 보고 다음 화면 결정) |
| `/login` | 로그인 / 가입 |
| `/prologue` | 프롤로그 (`scripts/prologue.json` 재생) |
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
│   ├── client   BookSearchClient 인터페이스 + Stub / Kakao 구현
│   └── library  LibraryClient(도서관 정보나루) 인터페이스 + Stub / Http 구현, 인기 추천 비율
├── genre     Genre, 카테고리 매핑, KDC·키워드 장르 보완(BookGenreResolver), UserGenreScore, PointPolicy, GenrePointService(점수·해금)
├── affection 호감도 규칙(AffectionPolicy), 변동 기록, 하루 상한
├── reflection 독후감 API (답장 + 선택지 3개 → 선택 → 호감도)
├── heroine   Heroine(마스터), UserHeroine(해금·호감도·메인)
├── chat      ChatMessage, SSE 컨트롤러
│   └── llm     LlmClient 인터페이스 + Gemini/Stub, PromptBuilder(말투 시트), GeminiApi(간격·재시도)
├── book/card  책 내용 카드 (BookCardSource, 기본 위키백과)
├── seed      장르 8 + 매핑 18 + 히로인 8 시드
├── config    Security, CORS, 게임 규칙 프로퍼티, 가상 스레드 executor
└── common    예외, 공통 엔티티
```

## 임의로 정한 기본값 (바꾸고 싶으면 여기)

- **점수**: 책 1권 15점, 리뷰 보너스 0점, 해금 문턱 30점, 80% 이상이면 책장 반짝임 → `application.yml` 의 `game.*`
- **장르 매핑**: `categoryName` 접두사 중 가장 긴 것이 이김(스텁 모드). 카카오 모드는 위 "도서 API" 절의 KDC·키워드 보완. "소설/시/희곡" 전체는 문학, 그 아래 추리·SF·판타지·시는 따로 뺌. 매핑 없는 카테고리(요리 등)는 점수 없이 서재에만 들어감 → `DataSeeder.seedMappings`
- **등급**: 읽은 책 0 신입, 3 정회원, 10 열혈 부원, 20 책벌레, 40 명예 부원 → `RankPolicy`
- **호감도**: 독후감 한 번에 +2~6 보통(`Δ = 1 + clamp(round(T×F×Q), -1, 5)`), 히로인별 하루 상한 +10, 상한 뒤엔 +1만. 채팅은 하루 첫 대화에만 +1 → `affection/AffectionPolicy`, 설계는 `claude-handoff/.../design-reading-affection-recs.md`
- **로비 상단 진행 막대**: 합류한 부원 수 / 전체 부원 수
- **스키마**: `ddl-auto: update` (prod 프로필도 동일). **나중에 Flyway 로 바꿀 것** — `update` 는 컬럼 이름 변경·삭제를 못 하고 이력이 안 남음. 바꿀 때: 운영 스키마를 `V1__baseline.sql` 로 뜨고 `baseline-on-migrate: true`, `ddl-auto: validate`
- **JWT**: 액세스 토큰만, 유효기간 7일. 리프레시 토큰은 아직 없음
- **같은 책 두 번 등록**: 409 (ALREADY_READ)
- **대화 기록**: 최근 20개를 LLM 컨텍스트로, 화면엔 최근 50개
- **PWA 아이콘**: 임시 SVG 하나 (`public/assets/icons/icon.svg`). 스토어급 PNG 아이콘은 나중에
- **로비 자리 배치**: `frontend/src/layout/layout.json` 에 폰 가로·데스크탑·세로 좌표를 따로 둠(`lobby.character`, `lobby.membersDock`, `lobby.topBar`, `lobby.bottomNav`, `lobby.bubble` 등). 개발 서버에서 `?edit=1` 로 열어 드래그로 조정·저장할 수 있어.
- **폰트**: Gowun Batang(제목) + Gowun Dodum(본문), 로비 시안과 같게

## 배포

### 프론트는 Cloudflare Pages, 백엔드는 내 PC (임시)

프론트는 `VITE_API_BASE` 가 비어 있으면 같은 사이트의 `/api` 로 요청해 (로컬 vite 프록시용). Pages 에는 프록시가 없으니 백엔드 주소를 빌드할 때 넣어 줘야 해.

1. **백엔드를 바깥에 열기** (PC에서, 백엔드 띄운 채로)
   ```
   cloudflared tunnel --url http://localhost:8080
   ```
   `https://xxxx.trycloudflare.com` 주소가 나와. 이 빠른 터널은 **켤 때마다 주소가 바뀌어서**, 바뀌면 2번을 다시 해야 해. 고정 주소가 필요하면 Cloudflare 계정에 도메인을 연결하고 이름 있는 터널(`cloudflared tunnel create`)을 쓰면 돼.
2. **Pages 설정** (Settings → Build)
   - Root directory `frontend`, Build command `npm run build`, Build output directory `dist`
   - Environment variables (Production) 에 `VITE_API_BASE` = 1번 주소 (끝에 `/api` 는 안 붙여도 됨)
   - 빌드할 때 박히는 값이라 바꾼 뒤엔 **Retry deployment** 로 다시 빌드해야 적용돼.
3. **백엔드가 Pages 주소를 허용하게** (`backend/.env` 또는 환경변수, 그다음 백엔드 재시작)
   ```
   CORS_ALLOWED_ORIGINS=http://localhost:5173,https://<프로젝트>.pages.dev,https://*.<프로젝트>.pages.dev
   ```
   뒤의 패턴은 브랜치·미리보기 배포 주소용.

PWA 서비스워커가 예전 빌드를 잡고 있으면 새 배포가 안 보일 수 있어. 그럴 땐 한 번 새로고침하거나 개발자도구 Application → Service Workers 에서 Unregister.

### 무료 호스팅에 올리기

조합 비교, 설정 순서, 환경변수 목록은 [`docs/deploy.md`](docs/deploy.md).

### 서버

`backend/Dockerfile` 만 있어. Kamal 설정은 나중에 기존 서버에 맞춰서.
