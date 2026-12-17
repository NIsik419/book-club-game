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

| # | 상태 | 위치 | 현상 및 원인 | 처리 내역 |
|---|---|---|---|---|
| 1 | 수정 완료 | `frontend/src/components/BookshelfBook.tsx`, `frontend/src/styles/global.css` | `prefers-reduced-motion: reduce` 환경에서 `onAnimationEnd`가 호출되지 않아 페이지 넘김(`flip`)이 멈춤. 잠긴 부원 탭 시 `stopPropagation()` 누락으로 왼쪽 페이지가 뒤로 넘어감. | reduced-motion 감지 시 즉시 페이지 전환하도록 분기하고, `.roster-item` 클릭에 무조건 `stopPropagation()` 추가. |
| 2 | 수정 완료 | `frontend/src/pages/ChatRoomPage.tsx` | 초기 `detail`/`history`에 `.catch()`·언마운트 가드 없음, `chatApi.send`에 `AbortController` 미전달, `addToShelf`가 `finally`에서 `setAdded` 호출해 실패 시에도 담김으로 표시. | `alive`·`AbortController` 취소 및 초기/담기 에러 표시 추가, `setAdded`를 성공 분기 및 `ALREADY_ON_SHELF` 409에서만 처리. |
| 3 | 수정 완료 | `frontend/src/api/client.ts` | `chatApi.send`가 `401` 시 `tokenStore.clear()` 누락, `JSON.parse`에 `try/catch` 없음, SSE 구분자 `\r\n\r\n` 미처리. | `401` 토큰 삭제 처리, `dispatch()` `JSON.parse` `try/catch` 보호, `/\r?\n\r?\n/` 및 `/\r?\n/` 분할과 abort 가드 추가. |
| 4 | 수정 완료 | `frontend/src/pages/HeroineProfilePage.tsx` | 잠긴 부원 URL 직접 진입 시 액션 버튼 노출로 400 발생, 로딩/404 빈 화면, `setMain` 중복 클릭 방지·예외 처리 누락. | `loading`/`error`(재시도)/`busyMain` 상태 추가, `s.unlocked`일 때만 액션 버튼 노출하고 잠긴 부원은 실루엣과 힌트만 표시. |
| 5 | 수정 완료 | `frontend/src/pages/ProloguePage.tsx`, `TutorialPage.tsx`, `LobbyPage.tsx` | `authApi.progress(...)` 및 로비 초기 `load()`에 `try/catch` 없음. 네트워크 오류 시 마지막 화면에 갇히거나 unhandled rejection 발생. | `ProloguePage`·`TutorialPage`에 `saving` 중복 방지 및 에러/재시도 UI 추가, `LobbyPage.load()`를 `try/catch`로 보호. |
| 6 | 수정 완료 | `frontend/src/pages/BookDetailPage.tsx` | 로딩 중·404 시 빈 헤더만 노출, `ReadingLogBox.submit`에 `if (busy) return` 누락 및 후속 `readingLogs()` 실패 시 에러 문구 노출. | `loading`/`error` 상태 분리 및 재시도 버튼 추가, `submit`에 `busy` 가드와 후속 조회 실패 무시(`.catch(() => null)`) 적용. |
| 7 | 수정 완료 | `frontend/src/components/RegisterFlow.tsx`, `frontend/src/demo/mockApi.ts` | `"읽는 중 담기"` 클릭 시 `"다 읽었어요!"`가 `"등록 중…"`으로 바뀜. `/demo` 검색에서 `WANT_TO_READ` 책이 `"이미 서재에 있어요"`로 표시되지 않음. | `savingAction: 'read' \| 'want' \| null`로 버튼 로딩 상태 분리, `mockApi.ts` `alreadyRead`를 백엔드와 동일하게 전체 서재 ISBN 기준으로 통일. |
| 8 | 수정 완료 | `frontend/src/pages/LoginPage.tsx` | 로그인 후 `refresh()` 실패 시 에러 없이 `/login`에 머무름, `quickStart` 예외 처리 누락, 닉네임 `maxLength={30}` 불일치. | `maxLength={12}`로 통일, `refresh()` 실패 시 연결 에러 표시, `quickStart`에 `try/catch/finally` 추가. |
| 9 | 수정 완료 | `frontend/src/components/HeroineFocus.tsx`, `frontend/src/components/BookCover.tsx` | `HeroineFocus` 320ms `setTimeout` cleanup 누락, `BookCover` `coverUrl` 변경 시 `broken` 리셋 누락. | `HeroineFocus` `stopTimer` `clearTimeout` 정리, `BookCover`에 `useEffect(() => setBroken(false), [coverUrl])` 추가. |

---

## P1 — 반응형 · 레이아웃 · UX 결함 (`844×390` / `1280×800` / `390×844`)

| # | 상태 | 항목 | 처리 내역 |
|---|---|---|---|
| 1 | 수정 완료 | **폰 가로(`844×390`) 화면 잘림 · 모달 오프스크린** (`CardDetail`, `BookshelfBook`, 로비 `.scene-shelf`) | `CardDetail` 가로 2단 미디어쿼리 추가, `BookshelfBook` 가로 높이·오버레이(`position: fixed` + 하단 탭바 숨김) 및 세로 `390px` 1열 행 레이아웃 적용, `.scene-shelf` 좌표를 3개 해상도 모두 뷰포트 내부로 클램핑. |
| 2 | 수정 완료 | **내부 화면 `430px` 좁은 기둥 고정 & 하단 탭바 가림** (`RegisterFlow`, `BookDetailPage`, `HeroineProfilePage`, `CardCollectionPage`, `ChatListPage`, `ChatRoomPage`, `MembersPage`) | `.app-frame`(`1280px`) + `.page`(`920px`, 하단 패딩 확보) 공용 폭 규칙으로 통일, `.shell-main` 음수 마진 제거, 가로·데스크탑 2단/다열 그리드 배치로 `844×390` 오버플로 해소. |
| 3 | 수정 완료 | **플로팅 UI 겹침** (`.demo-badge`, `.rate-toast`, `/bookmarks`) | `.demo-badge`를 가로/데스크탑 우하단(`ChatRoomPage`는 우상단)·세로 우상단(로비는 상단바 아래)으로 이동, `.rate-toast`를 헤더 아래로 내리고 `pointer-events: none` 적용, `/bookmarks` `layout.json`·패널 간격 조정 및 `"보기"` 클릭 시 안내 문구·하이라이트 피드백 강화. |
| 4 | 수정 완료 | **접근성 · 키보드 조작 · 딥링크 · 2D 서재 전환** | 클릭 가능 `<li>`(`MembersPage`, `ChatListPage`, `RegisterFlow`, `BookshelfBook`)를 `<button>`으로 교체하고 `HoloCard` 키보드 지원 추가, `PageHeader`·`BookmarkShopPage` 뒤로 버튼 `aria-label` 및 히스토리 없을 때 fallback 경로 추가, `Escape`로 모달 닫기(`BookshelfBook`, `CardDetail`, `DemoBadge`), 3D 서재 상단 `"목록 보기"` ↔ 2D `"3D 책장"` 전환 버튼 추가. |

### P1 수정 후 검증 스크린샷

| 화면 | 스크린샷 |
|---|---|
| 카드 상세 모달 가로 2단 (`844×390`) | ![카드 상세 모달 가로 2단 844x390](./img/p1-card-detail-844x390.webp) |
| 동아리방 책장 두쪽 책 (`844×390`) | ![동아리방 책장 두쪽 책 844x390](./img/p1-bookshelf-844x390.webp) |
| 동아리방 책장 세로 1열 (`390×844`) | ![동아리방 책장 세로 1열 390x844](./img/p1-bookshelf-390x844.webp) |
| 책갈피 화면 & "보기" 피드백 (`844×390`) | ![책갈피 화면 844x390](./img/p1-bookmarks-844x390.webp) |
| 3D 서재 "목록 보기" 전환 버튼 (`844×390`) | ![3D 서재 목록 보기 버튼 844x390](./img/p1-library-3d-844x390.webp) |
| 부원 화면 공용 920px 4열 (`1280×800`) | ![부원 화면 1280x800](./img/p1-members-1280x800.webp) |

---

## P2 — 디자인 통일성 & 비주얼 폴리시

| # | 상태 | 항목 | 처리 내역 |
|---|---|---|---|
| 1 | 수정 완료 | **남은 OS 이모지 → SVG 아이콘 통일 & 뒤로가기 화살표 통일** | `NavIcons.tsx`에 `BackIcon`, `CardsIcon`, `UnlockIcon`을 추가해 `MembersPage`(`🃏`), `BookDetailPage`(`🔖`), `HoloCard`(`📖`), `CardReveal`(`🔓`)를 SVG로 교체하고, `PageHeader`·`BookmarkShopPage`의 `‹`/`←`를 `BackIcon`으로 통일(히로인 대사 미변경). |
| 2 | 수정 완료 | **한글 줄바꿈(`word-break: keep-all`) & 개발자 용어 제거** | `RegisterFlow`의 `"스텁 모드라면…"` 문구를 자연스러운 안내로 교체하고, 주요 안내·설명·말풍선·모달 텍스트에 `word-break: keep-all` 적용. |
| 3 | 수정 완료 | **대비 · 상태 구분 · 스크롤바 · 로딩 깜빡임 개선** | 라이트 하단 탭바 비활성 색을 `#664937`로 강화, 3D 서재 황동 명판 그라데이션·글자색(`#1e1004`)·`metalness(0.42)` 조정, 추천 화면 `"✓ 읽을 책에 담음"` 전용 확인 필(`.is-added`) 적용, 얇은 커스텀 스크롤바 및 `useDelayedLoading`(180ms) 도입. |
| 4 | 보류 (스킵) | **스토리 배경 이미지 준비** (`bg_clubroom_day.png`, `bg_clubroom_evening.png`, `bg_stacks.png`) | 사용자가 추후 직접 아트 제작 후 `npm run art`로 투입 예정. |

### P2 수정 후 검증 스크린샷

| 화면 | 스크린샷 |
|---|---|
| 부원 화면 SVG 아이콘 & 라이트 탭바 대비 (`844×390`) | ![부원 화면 SVG 아이콘 및 탭바 대비 844x390](./img/p2-members-844x390.webp) |
| 카드 도감 BackIcon & OpenBookIcon (`844×390`) | ![카드 도감 SVG 아이콘 844x390](./img/p2-cards-844x390.webp) |
| 추천 화면 "✓ 읽을 책에 담음" 상태 구분 (`844×390`) | ![추천 화면 담음 상태 844x390](./img/p2-recommendations-844x390.webp) |
| 3D 서재 황동 명판 대비 (`1280×800`) | ![3D 서재 황동 명판 1280x800](./img/p2-library-3d-1280x800.webp) |
| 책 등록 안내 문구 & keep-all 줄바꿈 (`390×844`) | ![책 등록 안내 문구 390x844](./img/p2-register-390x844.webp) |
