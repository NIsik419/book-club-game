# 보고: Antigravity 작업 전체 정리 (메인 에이전트용)

작성: 2026-12-17. 작업 폴더 `bcg-ag`, 프론트(`frontend/`)만 건드림. 백엔드 변경 없음.
이전 작업은 PR #1~#4 로 main 에 합쳐짐. 마지막 로비 개편만 아직 브랜치에 있음.

## 한눈에 보기
| 순서 | 브랜치 / PR | 상태 | 요약 |
|---|---|---|---|
| 1 | `antigravity/design` / PR #1 | main 합침 | /library 를 3D 책장으로 교체 (2D 폴백 유지) |
| 2 | `antigravity/polish` / PR #2 | main 합침 | UI 다듬기 8개 작업 (해금 연출, 데스크탑 스케일, 대화 프레이밍, 등록, 독서 기록, 추천 화면 등) |
| 3 | `antigravity/fix-register-rig` / PR #3 | main 합침 | `/register` 에 "읽는 중 담기" 추가, 채린 2D 라이브 얼굴·머리·턱 분리 수정 |
| 4 | `antigravity/perf-opt` / PR #4 | main 합침 | 3D 책장·런타임·번들·이미지 최적화 |
| 5 | `antigravity/lobby-redesign` | **브랜치에만 있음, 미합침** | 로비 HUD·아이콘·부원 핀·색감 개편 |

## 1. 3D 책장 (PR #1, `antigravity/design`)
- `components/LibraryShelf3D.tsx` (three.js) 를 `pages/LibraryPage.tsx` 에 연결. 등록한 책을 장르별 칸에 꽂고, 책을 누르면 `/library/:id`.
- WebGL 이 안 되면 기존 2D 그리드로 폴백. `/demo` 에서도 동작. 폰 가로 844x390 과 데스크탑 지원.
- main 병합 중 `global.css` 충돌은 양쪽 변경 모두 살려서 해결.

## 2. UI 다듬기 8개 (PR #2, `antigravity/polish`)
1. 해금 연출 대사 줄(`.u-qt`)이 한 점으로 뭉치던 문제: `background-clip: text` 와 글자별 애니메이션 충돌이라 글자마다 그라디언트를 주도록 수정.
2. 데스크탑에서 해금 연출과 스토리/첫 만남 장면이 430px 좁은 칸에 갇히던 문제: 비율 유지하며 가로를 채우고, 하단 탭은 폰 가로처럼 숨김.
3. 대화 장면의 캐릭터가 작고 허벅지에서 잘리던 문제: 캐릭터를 키우고 아랫부분이 대사창 뒤로 들어가게. `layout.json` 의 `story.character`, `story.dialogue` 로 조정 가능.
4. 책 등록(별점 화면)이 폰 가로에서 스크롤 없이 안 보이던 문제: 가로 모드에서 2단(표지 | 별점·한줄평·버튼).
5. 잔손질: 독후감 입력 스크롤바(넘칠 때만), 튜토리얼 "나중에 할게요" 노출 단계 제한, 데모에서 독후감 건너뛸 때 "읽는 중이에요" 깜빡임 제거, 데모 선택지를 장르별로(에세이/시는 분위기·구절, 소설은 장면·인물).
6. "오늘 읽었어" 독서 기록(하루 1회, 메모 쓰면 추가 보너스)을 데모에서 점검·수정, 책갈피 수를 로비 상단에 표시.
7. 추천 화면(`/recommendations`) 신규: `GET /api/recommendations` 10권을 "요즘 인기" 작은 줄 + "너한테 맞을 책" 으로 표시, 읽을 책 담기 버튼, 채팅 추천 카드와 서재 "추천 받기" 버튼에서 진입. `demo/mockApi.ts` 에 가짜 데이터 추가.
8. 마지막 점검과 `NOTES-antigravity.md` 정리.

## 3. 등록·라이브 리그 수정 (PR #3, `antigravity/fix-register-rig`)
- `RegisterFlow.tsx` / `RegisterPage.tsx`: 책 등록 화면에서 읽는 중으로 담는 "읽는 중 담기" 버튼 (`bookApi.wantToRead`). 지금까지는 추천으로만 들어갈 수 있었음.
- `rig/RigActor.ts`: 채린 2D 라이브에서 얼굴·머리·턱 레이어가 따로 노는 문제 수정.
- 추천 화면 응답이 느린 건 프론트가 아니라 백엔드 API 쪽으로 보임 (Claude 담당으로 넘김).

## 4. 성능 최적화 (PR #4, `antigravity/perf-opt`)
**3D 책장**
- 가만히 있을 때는 렌더 루프를 완전히 멈춤 (움직임·트윈·패럴랙스 있을 때만 그림). 탭이 숨겨지면 정지.
- 그림자 맵을 매 프레임 갱신하지 않고 필요할 때만, 해상도도 1024/512 로 낮춤.
- 책 텍스처: 금박이 아닌 책의 metalness/roughness 맵 생략, 장식용 책은 16종 풀 + 공용 지오메트리로 드로우콜 6→2, 실제 책은 6→3. 한글 책등 선명도(PPM 1500, anisotropy 4)는 유지.
- 목재·명판·AO·소품 공유, 절차적 캔버스 모듈 캐시로 `/library/:id` 갔다 와도 즉시 복귀. 폰트 2초 대기·100ms 지연 제거. 탭 전환 때 빈 책장을 두 번 만들던 문제 해결.
**런타임·리그·카드**
- `RigStage` 매 프레임 `getBoundingClientRect()` 제거(ResizeObserver 캐시), 탭 숨김 시 정지. `RigActor` 매 프레임 객체 생성 제거.
- `useTilt` 가만히 있는 카드는 RAF 중단.
- `rig/meta.ts` 신규: pixi.js 없이 `hasRig` 만 쓰도록 분리해서 `LobbyPage` 가 `LiveLayer`/`HeroineFocus`/`BookshelfBook` 을 지연 로딩.
- `HeroineImage`/`StoryPlayer`: WebP 우선, 공용 이미지 캐시, 없는 `sitting.*` 요청 제거. `LobbyRoom` 은 `memo` + CSS 폴백 방을 이미지 실패 때만 마운트.
- CSS: 3D 서재 HUD 의 `backdrop-filter` 제거, 로비 부원 그림자의 `filter: blur` 를 그라디언트로, 정적 카드 썸네일의 3D 레이어 축소. 해금 연출 힌트 깜빡임은 JS 애니메이션과 충돌하지 않게 `.on` 클래스로 분리.
**번들·PWA·이미지**
- 라우트 12개 지연 로딩(`App.tsx`), 데모 `mockApi`/`DemoBadge` 는 `/demo` 일 때만 로딩(`main.tsx`), `react-vendor` 청크 분리. 첫 진입 JS 638 KB → 27.8 KB.
- PWA precache 에서 테스트 페이지와 3D/pixi 지연 청크 제외 (약 460 KiB).
- 히로인 PNG 10장을 WebP 로 변환, 안 쓰는 `backgrounds/library.png` 삭제: 12.08 MB → 1.15 MB. 백엔드 `CardCatalog` 가 아직 `.png` 경로를 주므로 `cardData.ts` 가 `.webp` 로 바꿔 줌.
- 확인: `npm run build` 통과, `/demo/library`, `/demo/lobby`, `/demo/cards` 를 3개 크기에서 보고 콘솔 에러·404 없음.

## 5. 로비 개편 (`antigravity/lobby-redesign`, 커밋 `547b3bd`, 미합침)
Jimin 이 "로비가 이상해 보인다"고 해서 원인 3가지를 순서대로 고침.
1. 앉은 부원이 허벅지에서 잘려 떠 있던 문제: 앉은 부원을 없애고 원형 초상화 핀 독("동아리방", `layout.json` 의 `lobby.membersDock`)으로 교체. `lobby.seat*` 는 삭제.
2. 메뉴: 하단 탭·상단 바의 OS 이모지를 SVG(`components/NavIcons.tsx`)로 교체. 로비와 3D 서재의 상·하단 바를 다크 우드+골드 톤으로 통일. 말풍선은 양피지 톤.
3. 색감: 메인 스탠딩에 노을빛 보정(sepia/brightness/drop-shadow).
4. 확대 화면(`HeroineFocus`)이 열리면 뒤쪽 메인 캐릭터·말풍선·독을 숨김.
- 바뀐 파일: `LobbyPage.tsx`, `BottomNav.tsx`, `NavIcons.tsx`(신규), `layout/layout.json`, `styles/global.css`, `lib/lobbySlots.ts`(미사용 삭제).
- 검증 완료: `origin/main`(PR #5) 병합 → `npm run build` 통과(`809ms`, precache 466 KiB) → `/demo/lobby`, `/demo/library`, `/demo/members` 브라우저 확인 완료(`1280×800`, `844×390`, `390×844`, 콘솔 에러 0건, 404 0건).
  - 브라우저 확인 중 잡은 2건 수정 완료: 세로(`390×844`) `lobby.membersDock` 말풍선 겹침(왼쪽 하단 `calc(100% - 80px)` 이동), 데스크탑(`1280×800`) 채린 클릭 시 상단바 32px 포커스 스크롤 밀림(`overflow: clip` 적용).

## 6. 캐시 헤더 · 공용 표정 폴백 · 문서 정리 (`antigravity/lobby-redesign` 추가 작업)
- **Task 1 (Cloudflare `_headers`)**: `frontend/public/_headers` 의 `/assets/*` 1년 immutable 규칙을 해시된 Vite 빌드 결과물(`/assets/*.js`, `/assets/*.css`)로만 한정하고, 이름이 고정된 아트 파일(`/assets/heroines/*`, `/assets/backgrounds/*`, `/assets/icons/*`, `/*.webp`)은 1일(`public, max-age=86400`), `/index.html` 과 `/` 는 `no-cache` 로 분리해 규칙이 겹치지 않게 수정.
- **Task 3 (공용 표정 아트 폴백)**: `HeroineImage.tsx` 에 `poseForExpression`·`useHeroineArt` 와 `expr` prop 을 추가하고 `lib/script.ts` 의 `poseFor` 가 이를 위임하도록 단일화. `StoryPlayer`, `ReflectionStep`, `ChatRoomPage`, `HeroineFocus`, `LobbyPage` 전체에서 공용 `resolvedArtCache`·`failedArtUrls` 로 `standing_<expr>` → `standing` 무스팸·무재시도 폴백 적용.
- **잔여 문서 정리**: `README.md` 에서 삭제된 `lobbySlots.ts` 언급을 `layout.json` (`?edit=1`) 기준으로 교체 (`global.css` 는 이미 정리됨).
- **검증**: `npm run build` 통과(`842ms`), `/demo` 에서 `otaku`(`standing_excited.webp`/`standing_tired.webp`/폴백)와 `seoha`(`standing.webp` 폴백)를 `844×390`, `1280×800`, `390×844` 로 확인(콘솔 에러 0건).

## 남은 일
- 로비 개편(`antigravity/lobby-redesign`) main 병합 여부는 Jimin 이 정함.
- 추천 화면이 느리거나 안 뜨는 건 PR #5(`claude2/backend-perf`)에서 백엔드 개선됨(실환경에서 확인 필요).
- `backend CardCatalog.java` 가 아직 `.png` 카드 경로를 줌. 백엔드에서 `.webp` 로 바꾸면 프론트의 경로 변환 코드를 지울 수 있음.

## Jimin 이 직접 만들거나 고쳐볼 그림·화풍
1. 부원별 정사각 얼굴 초상화 `assets/heroines/{code}/portrait.webp` (지금 핀은 스탠딩 그림을 잘라 씀). 성인(20세) 기준, 몸매 강조 없이.
2. 앉은 포즈 `sitting.webp` 또는 전신 그림, 부원을 가려줄 가구 전경 레이어.
3. 서하 등 스탠딩 그림의 조명을 노을 역광에 맞추기(림라이트).
4. `clubroom.webp` 배경과 캐릭터의 선 굵기·채도 맞추기.
5. (선택) 플레이어 아바타, 일러스트 탭 아이콘 세트.

## 규칙 준수
- main 에 직접 커밋·푸시 안 함. 합치기는 Jimin 이 말했을 때만.
- 새 요소 위치·크기는 `layout.json` + `place()`. 외부 API 호출·키 변경 없음.
- 테스트는 프론트 빌드(`npm run build`)와 브라우저 확인으로 함. 백엔드 테스트는 건드리지 않음.
