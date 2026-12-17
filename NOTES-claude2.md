# claude2/deploy-prep (2026-12-17) — 무료 호스팅 배포 준비

실제 배포는 안 함. 호스팅 비교·순서는 `docs/deploy.md`.

## 바뀐 것
- `backend/Dockerfile`: 의존성 캐시 레이어 고침, gradlew CRLF/실행 권한 처리, 비루트(uid 10001), `MaxRAMPercentage=75`, `TZ=Asia/Seoul`(날짜 로직이 `LocalDate.now()`), `prod` 프로필 기본.
- `application.yml`: `port: ${PORT:8080}`, actuator 는 health 만 + 체크 항목은 ping 만(DB·외부 API 없음). `SecurityConfig` 에서 나머지 `/actuator/**` 차단.
- `application-prod.yml` 추가. `JWT_SECRET` 이 없으면 시작 실패 (`JwtTokenProvider` 에서 검사).
- `CardCatalog` 그림 경로 `.webp`, `cardData.ts` 의 변환 코드 삭제. 경로의 파일이 실제로 있는지 보는 테스트 추가.
- README: Flyway 전환 메모, deploy.md 링크.

## 확인한 것
- `LANG=C.UTF-8 ./gradlew test`: 144개 전부 통과. 프론트 `npm run build` 통과.
- `docker build` 성공 (Windows, Docker 28.4). `src` 만 고친 재빌드에서 의존성 레이어 CACHED, 23초.
- 이미지를 512MB 제한 + `PORT=10000` + 진짜 Postgres 16 으로 실행: health UP, 메모리 292MB(기동 직후), uid 10001, KST, SQL 로그 0줄, DB 를 꺼도 health UP, `/actuator/env` 401, 다른 origin CORS 403.
- `JWT_SECRET` 없이 실행: 안내 메시지와 함께 exit 1.

## 못 한 것
- Render/Fly/Oracle 에 실제로 올려 본 것 없음. ARM(Oracle) 빌드, 0.1 CPU 기동 시간, 부하 시 메모리는 미확인.
- deploy.md 의 속도는 추정치. 무료 한도는 2026-12-17 검색 기준.

## main 에 합칠 때 주의
- main push = 프론트 즉시 배포인데 PC 백엔드는 자동으로 안 바뀜. **옛 백엔드는 아직 `.png` 를 주고 새 프론트는 변환을 안 하므로, PC 백엔드를 새 코드로 재시작하기 전까지 채린 카드 그림(1·2·5단계)이 깨짐.** 합치면 바로 백엔드도 재시작할 것.

---

# NOTES (Claude 2) — claude2/backend-perf

## Cloudflare 정적 자산 캐시 (`frontend/public/_headers`)

- `wrangler.jsonc` 의 `assets.directory` 가 `./dist` 라서, vite 가 `public/_headers` 를 `dist/_headers` 로 복사하면 Workers 정적 자산이 그대로 읽어. `wrangler.jsonc` 수정은 필요 없음.
- 확인: `npm run build` 후 `npx wrangler@4 dev`(로컬) → 로그 `Parsed 4 valid header rules`.
  | 경로 | Cache-Control |
  |---|---|
  | `/` | `no-cache` |
  | `/index.html` | `no-cache` (307 로 `/` 이동) |
  | `/assets/*.js` | `public, max-age=31536000, immutable` |
  | `/assets/**/*.webp` | 위 값이 두 번 이어 붙음(두 규칙에 다 걸림). 동작엔 문제 없음 |
  | `/lobby` 같은 SPA 경로, `/sw.js` | 기본값 `public, max-age=0, must-revalidate` |
- **주의:** `public/assets/` 의 히로인 그림·배경·아이콘은 파일 이름에 해시가 없어. 1년 immutable 이라 **같은 이름으로 그림을 바꾸면 이미 받은 브라우저에는 옛 그림이 남아.** 그림을 바꿀 땐 파일 이름을 바꾸거나(`standing-v2.webp`), 이 규칙을 해시 붙는 파일만으로 좁혀야 해.
- 실제 배포(Workers Builds)에서는 아직 확인 안 함. main 에 합쳐 배포된 뒤 `curl -I` 로 보면 돼.

## Perf baseline (main `d81e9da`, 2026-12-17)

### `GET /api/recommendations` 가 부르던 것 (전부 **순차**, 캐시가 빈 첫 요청 기준)

1. 점수 상위 3개 장르의 KDC 별 `loanItemSrch`(최근 30일, 30권). 최대 3번.
2. 칸을 받은 장르마다 순서대로
   - `recommandList`(mania): 그 장르에서 4점 이상 준 책이 있으면 1번
   - `loanItemSrch`(최근 1년): 장르의 KDC 마다 3쪽. KDC 6종(8·4·1·9·6·3) → 최대 18번. 실패한 KDC 는 캐시되지 않아 다음 장르가 또 부름
   - 카카오 키워드 검색 1번
3. 고른 10권마다 카카오 ISBN 조회(표지) 1번씩.

정보나루 최대 25번 안팎 + 카카오 20번 안팎. 연결 3초·읽기 8초, 전체 상한 없음. 추천 트랜잭션이 DB 커넥션을 잡은 채로 전부 기다림.

### 측정: baseline → Perf after (로컬 H2, 새 유저가 추리·에세이·과학 책 1권씩 5점, 카카오는 실제 호출)

| 정보나루 상태 | 첫 요청 before | **첫 요청 after** | 2·3번째 before | 2·3번째 after | after 첫 요청 내용 |
|---|---|---|---|---|---|
| 가짜 서버, 응답 0.3초 | 4.91s | **0.53s** | 0.30~0.35s | 0.01~0.04s | 10권, 인기 3권 |
| 가짜 서버, 응답 6초 | 84.65s | **3.58s** | 0.32~0.38s | 0.01~0.02s | 10권, 인기 0권, `partial` |
| 가짜 서버, 응답 없음 | 72.66s | **3.55s** | 72.3~72.4s | 0.01s | 10권, 인기 0권, `partial` |
| 실제 정보나루 (예열 끔) | 64.65s | **1.63s** | 1.36~5.52s | 0.01~0.03s | 10권, 인기 2권 |
| 실제 정보나루 (예열 켬, 운영 기본) | - | **1.43s** | - | 0.03~0.04s | 10권, 인기 3권 |

- before 와 같은 조건이 되게 `--recommend.warm-up=false` 로 쟀어(마지막 줄만 예열 켬).
- after 의 2·3번째는 **유저별 결과 캐시**에서 나온 값이야(덜 채워진 결과는 30초, 온전한 결과는 10분).
- 실제 정보나루는 상태마다 1회씩만 쟀어. 그때그때 응답 속도가 달라서 64.65s → 1.63s 가 전부 코드 덕이라고 볼 수는 없어. 상한은 가짜 서버 결과(3.6초 안팎)가 보장해 줘.

## 바뀐 동작

- **타임아웃:** 연결 2초, 읽기 4초, 재시도 1번(연결 실패·시간 초과·5xx 만, 200ms 뒤). `library.*` 설정.
- **시간 예산:** 정보나루·검색 결과는 3.5초, 응답 전체는 5초까지만 기다려(`recommend.source-timeout` / `total-timeout`). 늦은 호출은 취소하지 않아서 결과가 캐시에 남아.
- **동시 호출:** 가상 스레드 16개 + 대기 500개로 제한한 전용 executor.
- **서킷브레이커:** 연속 3번 실패하면 90초 동안 정보나루를 안 부름. 직접 구현(`CircuitBreaker`).
- **캐시(Caffeine):** 인기대출 6시간(전 유저 공용), 마니아·키워드·ISBN 조회 24시간, 유저 결과 10분.
  - 공용 캐시 키는 KDC·검색어·ISBN 뿐. 마니아 추천은 "기준 책 ISBN 묶음"이 키야. 책 한 권씩 나눠 부르면 호출 수가 최대 5배라 묶음을 유지했어.
  - 유저 결과 키는 유저 id + 서재·평점·점수·해금 상태라, 책을 등록하면 바로 다시 계산돼.
- **30일 중복 제외:** `user_recommendation_log` 테이블(`ddl-auto: update` 가 만듦). 추천 10권과 대화 중 카드 둘 다 기록. 후보가 모자라면 최근 추천 책을 다시 허용해서 칸을 비우지 않아.
- **응답:** 필드는 그대로, 일부 출처가 빠진 경우에만 `"partial": true` 추가.

## 성인 도서 필터의 근거

- 카카오 책 검색 문서의 응답 필드는 `title, contents, url, isbn, datetime, authors, publisher, translators, price, sale_price, thumbnail, status` 가 전부야. `status` 는 판매 상태라서 **성인·연령·분류 표시가 없어.** (developers.kakao.com/docs/ko/daum-search/dev-guide)
- 정보나루 공개 안내 페이지(data4library.kr/apiUtilization)에는 인기대출·추천 응답에 성인 표시가 있다는 설명이 없어. 응답 필드 전체 목록은 별도 매뉴얼이라 **확인 못 했어.**
- 그래서 `AdultBookFilter` 가 **제목·카카오 소개글의 표시 문구**(19금, 19세 미만 구독 불가, 성인만화 등)로만 걸러. 표시가 없는 성인 도서는 통과할 수 있어. 도서관 인기대출·마니아 추천 책은 제목만 먼저 보고, 표지 조회 때 소개글을 한 번 더 봐.
- 책 검색(`/books/search`)은 유저가 직접 찾는 것이라 거르지 않아.

## 느린 곳 점검 (Hibernate SQL 로그)

| API | 전 | 후 |
|---|---|---|
| `/recommendations` 의 `genre_category_mapping` 조회 | 25번(후보 책마다) | 1번(이후 0) |
| `/books/search` | 4 쿼리 | 1 쿼리 |
| `/cards`, `/cards/pending` | 코드상 카드마다 `exists`(호감도가 높으면 수십 번) | 3 쿼리 |

- 나머지 조회 API 는 1~3 쿼리, 데이터가 늘어도 그대로였어. 인덱스는 추가하지 않았어.
- **Gemini:** 연결 10초·요청 120초는 있었지만 요청 타임아웃은 응답 헤더까지만 적용돼. 본문 읽기에도 120초 상한을 더했어.

## CORS

- `--spring.profiles.active=dev`(DB 없이면 `h2,dev`)면 `http://localhost:*`, `http://127.0.0.1:*` 허용. 프로필을 안 켠 운영 값은 그대로.

## 확인 못 한 것

- PostgreSQL 에서는 안 돌려 봤어(로컬 Docker 가 꺼져 있어서 H2 로만).
- 실서버, 브라우저의 `/recommendations` 화면은 확인 안 했어.
