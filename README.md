# 책 동아리 (가제)

책을 읽고 등록하면 장르 점수가 쌓이고, 30점(책 2권)이 되면 그 장르를 맡은 부원이 동아리에 합류하는 수집형 웹앱(PWA)입니다. 책 등록과 추천, 독후감 답장, 부원 대화, 호감도와 해금을 Spring Boot 백엔드와 React 프론트엔드로 만들고 있습니다. 2026년 12월 15일에 시작한 개인 프로젝트입니다.

## 화면

| 로비 | 부원 대화 |
|---|---|
| ![로비 화면](docs/lobby.png) | ![부원 대화 화면](docs/discussion.png) |

## 문제 → 판단 → 결과: 부원과 책 토론하기

**문제.** 부원의 대사는 LLM(Gemini Flash-Lite)이 씁니다. 그런데 모르는 책을 읽은 척했고, 답장에서 사실을 틀리거나 결말을 먼저 말하기도 했습니다.

**판단.** 2026년 12월 21일과 22일에 다섯 가지 방법을 실험했습니다. 나아졌다는 근거가 있는 두 가지만 쓰고, 나머지 세 가지는 플래그를 끈 채로 두기로 했습니다.

### 효과를 확인한 것

| 방법 | 확인한 내용 |
|---|---|
| 채팅 책 카드 | 정보를 찾지 못한 책에서 아는 척하던 답이 "아직 끝까지 못 읽어서 잘 모르겠네"로 바뀌었습니다 (전후 각 1회). |
| 답장 가드 | "카드에 없는 사건은 단정하지 않기", "결말은 상대가 먼저 꺼낸 경우만 말하기" 규칙입니다. 사실 오류와 결말 노출이 있던 『동물 농장』을 6회 다시 돌렸을 때 같은 실패가 나오지 않았습니다. |

### 효과가 없어 꺼 둔 것

| 방법 | 끈 이유 |
|---|---|
| 토론 축 (책마다 찬반 주제를 미리 생성) | 5권 중 1권의 답장만 축을 썼습니다. 독후감 화제와 맞지 않으면 쓰이지 않았습니다. |
| 장면 앵커 (책의 장면을 프롬프트에 추가) | 5권을 있음·없음으로 3회씩, 모두 30회 비교했습니다. 가장 큰 차이가 3점 만점에 0.33점이라 우연과 구분할 수 없었습니다. |
| JSON 구조화 (입장·교정·근거를 대사보다 먼저 결정) | 7개 사례에서 형식은 모두 지켰지만 입장 유지는 기존 방식 7/7, JSON 6/7이었습니다. 반박하기로 정해 놓고 대사는 물러난 경우가 있었습니다. |

**결과와 한계.** 재료를 더 넣는 것보다 실패를 막는 규칙이 나았습니다. 다만 표본이 작고 채점의 상당 부분을 Claude가 했으므로, 위 수치는 방향을 정하는 데만 썼습니다. 아직 못 막은 문제도 있습니다. 『페르마의 마지막 정리』는 6회 중 4회 자료에 없는 주장을 했고, "(가칭) 오타쿠 부원" 같은 내부 이름표가 답장에 새기도 했습니다.

책 카드, 가드, 토론 축, 앵커 코드는 [`claude/m2-chat-bookcard`](https://github.com/NIsik419/book-club-game/tree/claude/m2-chat-bookcard) 브랜치에 있고 main에는 아직 합치지 않았습니다. JSON 실험 코드는 공개 브랜치에 올리지 않았습니다. 앵커 비교 원문은 [반복 측정 기록](https://github.com/NIsik419/book-club-game/blob/claude/m2-chat-bookcard/docs/persona/tests/2026-12-22-m2-anchors/repeat-z2d.md)에서 볼 수 있습니다.

## AI를 쓴 곳과 쓰지 않은 곳

게임 안에서 LLM은 부원의 대사와 독후감 선택지 문장을 쓰고, 독후감의 성의를 0~2점으로 매깁니다. 호감도는 서버의 `AffectionPolicy`가 말투 선호, 책 적합도, 성의 점수로 계산합니다. LLM 점수가 움직일 수 있는 폭은 ±20%로 묶었고, 하루 상한도 서버가 적용합니다. 장르 점수, 부원 해금, 책 추천 순위에는 LLM을 쓰지 않습니다. LLM 응답은 줄 수·길이·선택지 개수·점수 범위를 서버가 검사하고, 어긋나거나 호출이 실패하면 고정 답장으로 바꿉니다.

개발에서는 구현을 Claude와 Antigravity에 브랜치별로 나눠 맡기고, PR로 확인한 뒤 합쳤습니다. 페르소나 대본도 Claude가 초안을 쓰고 제가 검수합니다. 반응 예시 72개(부원 9명) 가운데 4명분의 검수를 마쳤고, 아직 게임에는 넣지 않았습니다.

## 구성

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
# 프론트 포트가 5173이 아니면: ./gradlew bootRun --args="--spring.profiles.active=dev"  (localhost 모든 포트 CORS 허용)

# 3) 프론트 (http://localhost:5173, /api 는 8080 으로 프록시)
cd frontend
npm install
npm run dev
```

브라우저 개발자도구에서 모바일 화면(예: iPhone 14)으로 보면 가장 자연스럽습니다. PC에서도 로비를 뺀 화면은 가운데 430px 폭으로 보입니다. 로비는 가로 화면 기준입니다.

### Docker 없이 바로 띄워보기

```bash
cd backend
./gradlew bootRun --args='--spring.profiles.active=h2'
```
H2 메모리 DB라서 껐다 켜면 데이터가 사라집니다. H2 콘솔: http://localhost:8080/h2-console (JDBC URL `jdbc:h2:mem:bookclub`)

### 테스트 / 빌드

```bash
cd backend && ./gradlew test       # 단위 테스트 + 통합 테스트(H2)
cd frontend && npm run build
```

## 이미지 넣는 곳 (NovelAI 그림 교체)

`frontend/public/assets/heroines/{코드}/standing.png` 에 넣으면 됩니다. png 가 있으면 png를, 없으면 같은 이름의 임시 svg를 보여줍니다.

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

- 로비에서 앉아 있는 부원은 `sitting.png` 를 찾습니다 (예: `heroines/chaerin/sitting.png`). 없으면 `standing` 그림으로 대체합니다.
- 오타쿠 부원은 포즈가 두 개입니다: `standing_tired.png` (로비·명부), `standing_excited.png` (대화·프로필). 없으면 `standing.png` 로 대체합니다.
- Transparent BG 켠 세로 그림을 그대로 쓰면 됩니다. 잠긴 부원 실루엣은 같은 그림에 CSS 필터를 씌워 만들기 때문에 따로 필요 없습니다.
- 로비 배경: `frontend/public/assets/backgrounds/library.png` 를 넣으면 CSS 로 그린 방(시안 A 나무 도서관) 대신 그 그림이 깔립니다. 오른쪽 책장 자리는 그대로 눌리는 영역으로 남습니다.
- 이름이 정해지면 백엔드 `seed/DataSeeder.java` 의 이름·성격·로비 대사를 수정합니다 (프롤로그·튜토리얼·첫 만남 대사는 `frontend/src/scripts/` JSON). 코드(`history` 등)는 이미지 폴더 이름이라 바꾸려면 둘 다 바꿔야 합니다. 시드는 장르 테이블이 비어 있을 때만 들어가므로, 수정한 뒤에는 DB를 비우고(`docker compose down -v`) 다시 띄웁니다.

### PNG → WebP 일괄 변환 (`npm run art`)

새 히로인 일러스트나 스토리 배경 PNG를 폴더에 모아 두고 아래처럼 실행하면 WebP(알파 유지, quality 85)로 변환해서 알맞은 폴더에 넣습니다:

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
- 기존 파일이 있으면 `--force` 없이는 덮어쓰지 않습니다. 브라우저는 아트 파일을 하루(`max-age=86400`) 캐시하므로 교체한 그림은 폰에서 최대 하루 뒤에 보일 수 있습니다.

## API 키 넣는 곳

전부 환경변수로 받습니다. 넣지 않으면 스텁으로 동작하므로 키 없이도 전체 흐름을 확인할 수 있습니다.

| 환경변수 | 기본값 | 설명 |
|---|---|---|
| `BOOK_PROVIDER` | `stub` | `kakao` 로 바꾸면 카카오 책 검색 (알라딘 Open API 는 닫혀서 제거) |
| `KAKAO_REST_KEY` | (빈 값) | 카카오 REST API 키. `kakao` 모드에서 필수 |
| `LIBRARY_PROVIDER` | `stub` | `data4library` 로 바꾸면 도서관 정보나루 호출 (인기대출·추천·장르 보완) |
| `LIBRARY_API_KEY` | (빈 값) | 정보나루 인증키(`authKey`). `data4library` 모드에서 필수 |
| `RECOMMEND_POPULAR_RATIO` | `0.25` | 추천 중 "요즘 인기"(인기대출)를 쓰는 비율. 열 번에 두세 번 |
| `LLM_PROVIDER` | `auto` | `auto`: `LLM_API_KEY` 가 있으면 Gemini, 없으면 stub / `gemini`: 키 없으면 경고 후 stub / `stub`: 고정 답장 (아래 참고) |
| `LLM_API_KEY` | (빈 값) | Google AI Studio **무료 티어** 키. 환경변수/`.env` 로만 넣습니다 |
| `LLM_MODEL` | `gemini-3.5-flash-lite` | |
| `BOOK_CARD_SOURCE` | `wikipedia` | 독후감 답장에 붙일 책 줄거리·인물 카드의 출처. `none` 이면 조회 안 함 |
| `JWT_SECRET` | 개발용 값 | 운영에선 32바이트 이상 랜덤 값 필수 |
| `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` | docker-compose 값 | |
| `CORS_ALLOWED_ORIGINS` | `http://localhost:5173,http://localhost:4173` | 쉼표로 여러 개, `https://*.xxx.pages.dev` 같은 패턴도 가능 |

키는 `backend/.env` 에 `KEY=값` 으로 적어도 됩니다 (`application.yml` 이 `optional:file:.env[.properties]` 로 읽음). `backend/.env.example` 을 복사해서 쓰고, `.env` 는 `.gitignore` 에 있어서 커밋되지 않습니다. 키를 로그·커밋·채팅에 붙여 넣지 마세요. 외부 도서 API 호출이 실패해도 예외 메시지엔 URL·키를 싣지 않습니다 (정보나루는 키가 쿼리스트링에 들어가서 특히 중요합니다). 테스트는 `.env` 가 있어도 stub 으로만 돌아갑니다.

IntelliJ를 쓰면 Run Configuration → Environment variables 에 넣어도 됩니다.

스텁 도서 검색은 장르별 샘플 책 22권을 갖고 있습니다. "추리", "삼체", "에세이", "만화", "자기계발" 같은 단어로 검색해 보세요. (ISBN 은 `979000000xxxx` 가짜 값)

### 도서 API (카카오 + 도서관 정보나루)

| 용도 | 쓰는 곳 | 코드 |
|---|---|---|
| 검색·표지·소개글 | 카카오 책 검색 `GET https://dapi.kakao.com/v3/search/book` (`Authorization: KakaoAK {키}`) | `book/client/KakaoBookClient` (공통 인터페이스 `BookSearchClient`) |
| 인기대출 "요즘 인기" 칸 | 정보나루 `loanItemSrch` | `book/library/HttpLibraryClient.popularLoans`, `PopularRecommendPolicy` |
| 취향 추천 후보 | 정보나루 `recommandList` (`type=mania`, 4점 이상 준 책 최대 5권) + 장르별 1년 인기대출 풀 + 카카오 키워드 | `recommend/RecommendationService` |
| 장르 보완 | 정보나루 `srchDtlList`(KDC·책소개), `keywordList` | `genre/BookGenreResolver` |

- **표지는 카카오 `thumbnail` 만 씁니다.** 정보나루 `bookImageURL` 은 비영리 화면 표시만 허용되고 저장·재배포·AI 입력이 금지라서 코드(`LibraryBook` 등)에서 아예 받지 않습니다.
- **장르 보완 순서** (카카오엔 카테고리가 없음): ① 카테고리 문자열이 있으면(스텁) 기존 접두사 매핑 → ② 책을 **등록할 때만** 정보나루 상세의 KDC 분류로 큰 갈래(시·수필, 경제경영, 역사·예술, 인문·과학, 소설=문학) 결정 → ③ 소설이면 책소개·키워드로 추리·SF·판타지·만화로 세분화(`KeywordGenreClassifier`) → ④ 정보나루가 꺼져 있거나 실패하면 제목·카카오 소개글 키워드만. 검색 목록 화면은 호출을 아끼려고 ④만 쓰기 때문에 등록 후 장르와 다를 수 있습니다.
- KDC 번호 → 장르 규칙(`KdcGenreMapper`)과 키워드 목록은 제안값입니다. 실제 책 데이터로 점검하는 일이 남아 있습니다.

- **정보나루가 실패해도 게임은 계속됩니다.** 키 승인 전(`vitalizationErr`)·틀린 키처럼 HTTP 200 에 오류를 담아 오는 응답(`error`·`errCode`·`errMsg` 등 필드), HTTP 오류, 시간 초과(연결 2초·읽기 4초, 재시도 1번), 빈 응답, JSON 이 아닌 응답은 `HttpLibraryClient` 가 경고 로그 한 줄(키·URL 없음)을 남기고 `BookApiException` 으로 바꿉니다. "요즘 인기" 칸은 건너뛰고 카카오 검색 추천으로, 등록 때 장르 보완은 제목·소개글 키워드 판별로 넘어갑니다. `LIBRARY_PROVIDER=data4library` 인데 키가 비어 있어도 기동은 하고(경고 한 번) 정보나루만 부르지 않습니다.

### 추천 알고리즘 (`GET /api/recommendations`, 10권)

- **"요즘 인기" 2~3칸** (`RECOMMEND_POPULAR_MIN`/`MAX`): 상위 장르 KDC 의 최근 30일 인기대출. 이 책들은 취향 칸 후보에서 아예 뺍니다. 2·5·8번째 자리에 섞습니다.
- **취향 칸 7~8칸**: 장르 점수 비율로 칸 배분(`SlotAllocator`, 한 장르 최대 4칸). 장르마다 후보 = ① 그 장르에서 4점 이상 준 책의 정보나루 마니아 추천 ② 장르 KDC 1년 인기대출 1~300위 ③ 카카오 키워드 검색.
- **점수** (`RecommendationRanker`): 0.35 취향 + 0.25 품질 + 0.20 덜 메이저함 + 0.10 작가 취향 + 0.10 신간(문학은 0). 인기대출 상위 10% 는 메가 베스트셀러로 제외, 20~70% 구간이 덜 메이저함 1.0. 같은 작가·시리즈는 한 번만, 상위 10개에서 점수 비례 무작위.
- 바깥 호출은 동시에 하고 전체 5초 안에 온 것만 씁니다. 캐시: 인기대출 6시간, 마니아·키워드 24시간, 유저 결과 10분. 정보나루가 다 실패해도 카카오로 채우고, 연속 3번 실패하면 90초 동안 부르지 않습니다.
- 최근 30일 안에 추천한 책과 성인 표시가 있는 책은 뺍니다 (`NOTES-claude2.md`).
- 실제 응답 모양 확인: `LIBRARY_PROVIDER=data4library` + `LIBRARY_API_KEY` 를 `.env` 에 두고 `./gradlew bootRun --args="--library.probe=true"`. 키는 `***` 로 가려서 응답 구조만 출력하고 끝납니다.

**아직 확인하지 못한 것 (정보나루 매뉴얼 v20260620 요약만 보고 작성했습니다)**
- 응답 JSON 의 정확한 최상위 구조. `response.docs[].doc{…}`(인기대출), `docs[].book{…}`(추천)로 짜 놓고, 구조가 달라도 읽히도록 느슨하게 파싱합니다. `format=json` 이 모든 API 에서 되는지도 실제 호출로 확인해야 합니다.
- `srchDtlList`·`keywordList` 응답 필드명 (`class_no`, `class_nm`, `description`, `word`, `weight` 는 이름만 믿고 트리에서 찾는 방식).
- `loanItemSrch` 의 `kdc`·`dtl_kdc`·`age`·`pageSize`·`pageNo` 허용 값과 `pageSize` 상한(매뉴얼 요약엔 최대 5000건).
- 일일 호출 한도, 이용약관의 출처 표기 조건, https 지원 여부(매뉴얼은 `http://data4library.kr/api/` 라서 키가 평문으로 나감 → https 가 되면 `LIBRARY_BASE_URL` 로 바꿔야 합니다).
- 카카오는 `contents`(소개글)를 앞부분만 잘라서 주고, `isbn` 필드가 "ISBN10 ISBN13" 이라 13자리만 골라 씁니다. ISBN13이 없는 책은 검색 결과에서 빠집니다.
- 작성 당시에는 실제 키로 호출해 보지 못했습니다. 응답 파싱은 샘플 JSON 단위 테스트로만 확인했습니다.

### LLM (Gemini 무료 티어)

- `GeminiLlmClient`: 채팅은 `streamGenerateContent`(SSE) 로 조각을 그대로 흘리고, 독후감 답장은 JSON 스키마를 건 `generateContent` 한 번. 키는 `x-goog-api-key` 헤더로만 보내고 로그·예외 메시지에 넣지 않습니다.
- 무료 티어(분당 15회) 보호: 호출 **시작 간격 5초 이상**(설정해도 5초 밑으로는 내려가지 않습니다). 429 면 응답의 `retryDelay` 만큼 기다렸다 재시도, 일일 한도(`PerDay`)면 바로 포기합니다. 503(과부하)도 5·10·20초 백오프로 재시도합니다. 끝내 실패하면 독후감은 고정 답장(`FALLBACK`)으로 대체되고, 선택 전이면 같은 책의 독후감을 다시 쓸 수 있습니다(새 답장이 옛 것을 교체).
- 말투: `v2-prompts.md` 의 페르소나 블록을 `resources/llm/persona/{code}.txt`, 답장 규칙 v2 를 `resources/llm/reflection-template.txt` 로 옮겨 `PromptBuilder` 가 씁니다. **v2-prompts.md 의 말투 시트를 고치면 persona 파일도 같이 고쳐야 합니다** (`PromptBuilderTest` 가 두 쪽이 같은지 확인). 말투 시트가 없는 부원(가칭 3명)은 `Heroine.personality` 로 대신합니다. 길이 규칙은 v3 에서 완화한 값(줄 120자·합 320자·선택지 30자·물음표 2개)을 썼습니다.
- 책 내용: `book/card/BookCardSource` 인터페이스. 기본 `WikipediaBookCardSource` 가 한국어 위키백과에서 줄거리·등장인물 섹션을 잘라(개요 250자·줄거리 600자·인물 400자) 프롬프트의 `<book_card>` 에 붙입니다. 못 찾으면 서점 소개글만, 그것도 없으면 `confidence: low` 로 "안 읽었다고 솔직히 말하기" 규칙이 걸립니다. 정보나루 데이터(`bookImageURL` 포함)는 DB 저장도 프롬프트 입력도 하지 않습니다. 다른 소스를 쓰려면 `BookCardSource` 구현체를 만들고 `book-card.source` 로 고르면 됩니다.
- 독후감 답장의 LLM 호출은 DB 트랜잭션 밖에서 합니다(검증 → LLM → 저장 세 단계). 호출 간격 때문에 몇 초~1분 걸릴 수 있어서 커넥션을 붙잡지 않게 하려는 것입니다.
- 테스트는 `application-test.yml` 이 `llm.provider=stub`, `book-card.source=none` 으로 고정해서 키가 환경에 있어도 외부 호출을 하지 않습니다.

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

대화가 POST + SSE 라 브라우저 `EventSource` 대신 `fetch` 스트림을 직접 파싱합니다 (`frontend/src/api/client.ts`).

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

## 임의로 정한 기본값

- **점수**: 책 1권 15점, 리뷰 보너스 0점, 해금 문턱 30점, 80% 이상이면 책장 반짝임 → `application.yml` 의 `game.*`
- **장르 매핑**: `categoryName` 접두사 중 가장 긴 것이 이김(스텁 모드). 카카오 모드는 위 "도서 API" 절의 KDC·키워드 보완. "소설/시/희곡" 전체는 문학, 그 아래 추리·SF·판타지·시는 따로 뺌. 매핑 없는 카테고리(요리 등)는 점수 없이 서재에만 들어감 → `DataSeeder.seedMappings`
- **등급**: 읽은 책 0 신입, 3 정회원, 10 열혈 부원, 20 책벌레, 40 명예 부원 → `RankPolicy`
- **호감도**: 독후감 한 번에 +2~6 보통(`Δ = 1 + clamp(round(T×F×Q), -1, 5)`), 히로인별 하루 상한 +10, 상한 뒤엔 +1만. 채팅은 하루 첫 대화에만 +1 → `affection/AffectionPolicy`, 설계는 `claude-handoff/.../design-reading-affection-recs.md`
- **로비 상단 진행 막대**: 합류한 부원 수 / 전체 부원 수
- **스키마**: `ddl-auto: update` (prod 프로필도 동일). **나중에 Flyway로 바꿀 예정입니다.** `update` 는 컬럼 이름 변경·삭제를 못 하고 이력이 남지 않습니다. 바꿀 때: 운영 스키마를 `V1__baseline.sql` 로 뜨고 `baseline-on-migrate: true`, `ddl-auto: validate`
- **JWT**: 액세스 토큰만, 유효기간 7일. 리프레시 토큰은 아직 없습니다
- **같은 책 두 번 등록**: 409 (ALREADY_READ)
- **대화 기록**: 최근 20개를 LLM 컨텍스트로, 화면엔 최근 50개
- **PWA 아이콘**: 임시 SVG 하나 (`public/assets/icons/icon.svg`). 스토어급 PNG 아이콘은 나중에
- **로비 자리 배치**: `frontend/src/layout/layout.json` 에 폰 가로·데스크탑·세로 좌표를 따로 둠(`lobby.character`, `lobby.membersDock`, `lobby.topBar`, `lobby.bottomNav`, `lobby.bubble` 등). 개발 서버에서 `?edit=1` 로 열어 드래그로 조정·저장할 수 있습니다.
- **폰트**: Gowun Batang(제목) + Gowun Dodum(본문), 로비 시안과 같게

## 배포

### 프론트는 Cloudflare Pages, 백엔드는 개인 PC (임시)

프론트는 `VITE_API_BASE` 가 비어 있으면 같은 사이트의 `/api` 로 요청합니다 (로컬 vite 프록시용). Pages에는 프록시가 없으므로 백엔드 주소를 빌드할 때 넣어야 합니다.

1. **백엔드를 바깥에 열기** (PC에서, 백엔드 띄운 채로)
   ```
   cloudflared tunnel --url http://localhost:8080
   ```
   `https://xxxx.trycloudflare.com` 주소가 나옵니다. 이 빠른 터널은 **켤 때마다 주소가 바뀌어서**, 바뀌면 2번을 다시 해야 합니다. 고정 주소가 필요하면 Cloudflare 계정에 도메인을 연결하고 이름 있는 터널(`cloudflared tunnel create`)을 쓰면 됩니다.
2. **Pages 설정** (Settings → Build)
   - Root directory `frontend`, Build command `npm run build`, Build output directory `dist`
   - Environment variables (Production) 에 `VITE_API_BASE` = 1번 주소 (끝에 `/api` 는 붙이지 않아도 됩니다)
   - 빌드할 때 박히는 값이라 바꾼 뒤엔 **Retry deployment** 로 다시 빌드해야 적용됩니다.
3. **백엔드가 Pages 주소를 허용하게** (`backend/.env` 또는 환경변수, 그다음 백엔드 재시작)
   ```
   CORS_ALLOWED_ORIGINS=http://localhost:5173,https://<프로젝트>.pages.dev,https://*.<프로젝트>.pages.dev
   ```
   뒤의 패턴은 브랜치·미리보기 배포 주소용.

PWA 서비스워커가 예전 빌드를 잡고 있으면 새 배포가 안 보일 수 있습니다. 그럴 때는 한 번 새로고침하거나 개발자도구 Application → Service Workers 에서 Unregister 합니다.

### 무료 호스팅에 올리기

조합 비교, 설정 순서, 환경변수 목록은 [`docs/deploy.md`](docs/deploy.md).

### 서버

지금은 `backend/Dockerfile` 만 있습니다.
