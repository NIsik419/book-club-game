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

### 측정 (로컬 H2, 새 유저가 추리·에세이·과학 책 1권씩 5점, 카카오는 실제 호출)

| 정보나루 상태 | 첫 요청 | 2번째 | 3번째 | 첫 요청의 정보나루 호출 |
|---|---|---|---|---|
| 가짜 서버, 응답 0.3초 | 4.91s | 0.30s | 0.35s | 14 |
| 가짜 서버, 응답 6초 | **84.65s** | 0.38s | 0.32s | 14 |
| 가짜 서버, 응답 없음 | **72.66s** | **72.29s** | **72.39s** | 9 |
| 실제 정보나루 | **64.65s** | 5.52s | 1.36s | (안 셈) |
