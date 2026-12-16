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
