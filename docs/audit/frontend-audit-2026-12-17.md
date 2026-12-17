# 프론트엔드 전체 플로우 문제점 & 디자인 개선점 보고서

- **기준 커밋**: `main` (`38d93df`, PR #15 머지 직후)
- **점검 범위**: `/demo` 전체 유저 플로우(스플래시 → 로그인 → 프롤로그 → 튜토리얼 → 로비 → 책장 책/책갈피/설정 → 책 등록/검색/해금/독후감 → 3D 서재/상세/추천 → 부원/프로필/카드 도감 → 채팅/429 → 404)
- **검증 환경**: `844×390` (폰 가로 주력), `1280×800` (데스크탑), `390×844` (폰 세로) 브라우저 E2E 실사 + 전체 `frontend/src/` 코드·CSS 감사

---

## 주요 이슈 현장 스크린샷

| 화면 | 스크린샷 |
|---|---|
| 카드 상세 모달 하단 버튼 잘림 (`844×390`) | ![카드 상세 모달 하단 버튼 잘림 844x390](./img/card-detail-844x390.webp) |
| 동아리방 책장 두쪽 책 하단 잘림 및 탭바 겹침 (`844×390`) | ![동아리방 책장 두쪽 책 하단 잘림 및 탭바 겹침 844x390](./img/bookshelf-844x390.webp) |
| 동아리방 책장 두쪽 책 좁은 칼럼 줄바꿈 (`390×844`) | ![동아리방 책장 두쪽 책 좁은 칼럼 줄바꿈 390x844](./img/bookshelf-390x844.webp) |
| 책 등록 점수 화면 430px 제한 및 하단 탭바 가림 (`844×390`) | ![책 등록 점수 화면 430px 제한 및 하단 탭바 가림 844x390](./img/register-score-844x390.webp) |
| 책 상세 화면 스크롤 잘림 및 하단바 겹침 (`844×390`) | ![책 상세 화면 844x390 스크롤 잘림 및 하단바 겹침](./img/bookdetail-844x390.webp) |
| 채팅 429 토스트 상단 헤더 겹침 (`844×390`) | ![채팅 429 토스트 상단 헤더 겹침 844x390](./img/chat-429-844x390.webp) |

---

## P0 — 기능 버그 · 크래시 · 예외 처리 누락 (배포 전 필수 수정)

| # | 상태 | 위치 | 현상 및 원인 | 권장 수정 |
|---|---|---|---|---|
| 1 | 미수정 | `frontend/src/components/BookshelfBook.tsx:71-100`, `frontend/src/styles/global.css:283` | `prefers-reduced-motion: reduce` 환경에서 `animation: none !important` 때문에 `onAnimationEnd`가 영원히 호출되지 않아 페이지 넘김 상태(`flip`)가 멈춤. 또한 잠긴 부원 탭 시 `stopPropagation()` 누락으로 왼쪽 페이지가 뒤로 넘어감. | reduced-motion 감지 시 즉시 페이지 전환 + 잠긴 부원 클릭에 `stopPropagation()` 추가. |
| 2 | 미수정 | `frontend/src/pages/ChatRoomPage.tsx:29-69` | ① 초기 `detail`/`history`에 `.catch()`·언마운트 가드 없음. ② `chatApi.send`에 `AbortController`를 안 넘겨 방 이동/언마운트 후에도 스트림이 상태를 갱신함. ③ `addToShelf`가 `finally` 안에서 `setAdded`를 호출해 API 실패 시에도 `"읽을 책에 담음"`으로 잘못 표시됨. | `AbortController` 취소, `.catch()` 에러 표시, `setAdded`는 `try` 성공 분기(또는 `ALREADY_ON_SHELF` 409)에서만 처리. |
| 3 | 미수정 | `frontend/src/api/client.ts:217-285` | `chatApi.send`가 `401` 시 `tokenStore.clear()`를 누락, `JSON.parse(payload)`에 `try/catch` 없음, SSE 구분자를 `\n\n`만 처리해 프록시가 `\r\n\r\n`을 보내면 파싱 실패 가능. | `401` 처리 추가, `try/catch` 보호, `/\r?\n\r?\n/` 정규식 분할. |
| 4 | 미수정 | `frontend/src/pages/HeroineProfilePage.tsx:17-61` | 잠긴 부원 URL(`/members/chaerin`) 직접 진입 시 `"대화하기"`, `"로비에 세우기"` 버튼이 노출되어 400(`HEROINE_LOCKED`) 발생. 로딩/404 상태가 빈 화면으로 남고 `setMain`에 중복 클릭 방지·`.catch()` 없음. | `state.unlocked`일 때만 액션 버튼 노출, 로딩·에러 UI 추가, `busy` 가드. |
| 5 | 미수정 | `frontend/src/pages/ProloguePage.tsx:14-18`, `TutorialPage.tsx:31-35`, `LobbyPage.tsx:56-65` | `authApi.progress(...)` 및 로비 초기 `load()`에 `try/catch` 없음. 네트워크 오류 시 마지막 화면에 갇히거나 unhandled rejection 발생. | 에러 안내 + 재시도 버튼 및 `saving` 중복 방지. |
| 6 | 미수정 | `frontend/src/pages/BookDetailPage.tsx:22-120` | 로딩 중·404 시 빈 헤더만 노출. `ReadingLogBox.submit`에 `if (busy) return` 누락 및 후속 `readingLogs()` 실패 시 기록 성공인데도 에러 문구 노출. | 로딩/404 상태 분리, `busy` 가드, 후속 조회 실패는 조용히 무시. |
| 7 | 미수정 | `frontend/src/components/RegisterFlow.tsx:140-150`, `frontend/src/demo/mockApi.ts` | `"읽는 중 담기"` 클릭 시 클릭한 버튼이 아니라 옆의 `"다 읽었어요!"` 버튼이 `"등록 중…"`으로 바뀜. 또한 추천에서 담은 `WANT_TO_READ` 책이 `/demo` 검색에서 `"이미 서재에 있어요"`로 표시되지 않음(백엔드 `BookService`는 전체 서재 ISBN 기준). | `savingAction: 'read' \| 'want' \| null`로 분리, `mockApi.ts`도 백엔드와 동일하게 전체 서재 ISBN 기준으로 통일. |
| 8 | 미수정 | `frontend/src/pages/LoginPage.tsx:27-67` | 로그인 후 `refresh()`가 실패(`null`)하면 에러 없이 `/login`에 머무름. `quickStart` `try/catch` 누락. 닉네임 `maxLength={30}`이 설정 화면·백엔드(`2~12자`)와 불일치. | `maxLength={12}` 통일, `refresh()` 실패 시 연결 에러 표시, `quickStart` 예외 처리. |
| 9 | 미수정 | `frontend/src/components/HeroineFocus.tsx:109`, `frontend/src/components/BookCover.tsx:4-10` | `HeroineFocus` 320ms `setTimeout`이 cleanup에서 해제되지 않아 빠른 포즈 전환 시 입 움직임이 끊길 수 있음. `BookCover`는 `coverUrl` prop이 바뀌어도 `broken` state가 리셋되지 않음. | `clearTimeout` 정리, `BookCover`에 `useEffect(() => setBroken(false), [coverUrl])`. |

---

## P1 — 반응형 · 레이아웃 · UX 결함 (`844×390` / `1280×800` / `390×844`)

1. **폰 가로(`844×390`) 화면 잘림 · 모달 오프스크린**: `CardDetail` 가로 미디어쿼리 누락(`"폰 기울이기 켜기"`/`"닫기"` 잘림), `BookshelfBook` 2행 잘림 및 세로 390px 좁은 칼럼 줄바꿈, 로비 `.scene-shelf` 핫스팟 오프스크린.
2. **내부 화면 `430px` 좁은 기둥 고정 & 하단 탭바 가림**: `RegisterFlow`(검색/점수/독후감), `BookDetailPage`, `HeroineProfilePage`, `CardCollectionPage`, `ChatListPage`, `ChatRoomPage`, `MembersPage`의 가로 폭 불일치 및 `844×390` 세로 오버플로.
3. **플로팅 UI 겹침**: `.demo-badge`가 8개 화면 좌상단 헤더/뒤로 버튼과 겹침, `.rate-toast`가 `ChatRoomPage` 상단 헤더를 가림, `/bookmarks` `844×390` 4번째 항목 미세 스크롤 및 `"보기"` 피드백 약함.
4. **접근성 · 키보드 조작 · 딥링크**: 3D 서재 키보드/2D 전환 링크 부재, 클릭 가능 `<li>`의 `<button>` 부재, `PageHeader` 뒤로 버튼 `aria-label` 누락, `Escape` 닫기 누락, `navigate(-1)` 딥링크 이탈.

---

## P2 — 디자인 통일성 & 비주얼 폴리시

1. **남은 OS 이모지 → SVG 아이콘 통일**: `MembersPage`(`🃏`), `BookDetailPage`(`🔖`), `HoloCard`(`📖`), `CardReveal`(`🔓`) 및 뒤로가기 아이콘(`‹` vs `←`) 통일.
2. **한글 줄바꿈(`word-break: keep-all`) & 개발자 용어 제거**: `RegisterFlow`의 `"스텁 모드라면…"` 문구 제거 및 주요 안내 문구 `word-break: keep-all` 적용.
3. **대비 · 상태 구분 · 스크롤바 개선**: 라이트 하단 탭바 비활성 아이콘 대비 강화, 3D 서재 금색 명판 글자색 강화, 추천 화면 `"읽을 책에 담음"` 스타일 분리, 커스텀 스크롤바 및 로딩 깜빡임 제거.
4. **스토리 배경 이미지 준비**: `bg_clubroom_day.png`, `bg_clubroom_evening.png`, `bg_stacks.png` → `npm run art`로 투입.
