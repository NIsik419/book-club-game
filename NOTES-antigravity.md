# Antigravity Polish Notes (`antigravity/polish`)

브랜치: `antigravity/polish` (`origin/main` 기준, `main`에 합치지 않음)
빌드: `cd frontend && npm run build` (`tsc -b && vite build`) 통과
브라우저 확인: `http://localhost:5174/demo` — 폰 가로(`844x390`), 데스크탑(`1280x800`), 폰 세로(`390x844`) 3종 화면에서 콘솔 에러 0건 확인.

## 작업별 변경 내역

### Task 1. 해금 연출 대사 한 줄 가독성 수정 (`fedc718`)
- `frontend/src/components/UnlockEvent.tsx`, `frontend/src/styles/global.css`
- 부모 `.u-qt`에 걸려 있던 `background-clip: text`가 글자별 `span` 애니메이션과 충돌해 왼쪽으로 뭉개지던 문제를 수정.
- 각 글자 `span`에 위치 비율(`--edge`) 기반 그라데이션과 `background-clip: text`를 직접 적용하고, 공백(`u-sp`) 폭 유지 및 애니메이션 종료 `filter: none` 처리.
- 3종 크기에서 히로인별 캐치프레이즈가 중앙 정렬·그라데이션 유지 상태로 끝까지 선명하게 읽히는 것 확인.

### Task 2. 데스크탑 해금 연출·대화 장면 확대 (`3c69ce8`)
- `frontend/src/styles/global.css`
- `.app-frame:has(.unlock-ev)`(`max-width: none`)와 `.app-frame:has(.story)`(`max-width: 1280px`)가 데스크탑에서도 430px 기둥에 갇히지 않고 가용 너비를 채우도록 확장(해금 무대는 `844:390` 비율 유지·중앙 정렬).
- 모든 화면 크기에서 해금 연출·스토리 장면 중 하단 탭바(`.bottom-nav`) 숨김 및 `.shell-main` 스크롤 방지.

### Task 3. 대화 장면 캐릭터 프레이밍 및 배치 편집기 연동 (`1691781`)
- `frontend/src/layout/layout.json`, `frontend/src/components/StoryPlayer.tsx`, `frontend/src/styles/global.css`
- `layout.json`의 `phone` / `desktop` / `portrait` 프로필에 `story.character`와 `story.dialogue`를 추가하고 `StoryPlayer`에서 `place('story.character')`, `place('story.dialogue')`로 연결(`?edit=1`에서 바로 조절 가능).
- 캐릭터 이미지를 더 크게 키우고 아래쪽 끝이 대사창 뒤에 자연스럽게 물리도록 배치해 허벅지 절단선이 드러나지 않게 정리.

### Task 4. 책 등록 별점·리뷰 화면 폰 가로 1화면 배치 (`644c325`)
- `frontend/src/components/RegisterFlow.tsx`, `frontend/src/styles/global.css`
- 가로 화면(`orientation: landscape`)에서 `.rate`를 2단(왼쪽 표지, 오른쪽 제목·작가·장르·별점·한 줄 리뷰·버튼)으로 재배치하고 폰 가로(`844x390`) 여백을 조절해 스크롤 없이 `다 읽었어요!` 버튼까지 한 화면에 들어오도록 수정.

### Task 5. 자잘한 UI·데모 마감 (`af5d32a`)
- `frontend/src/components/ReflectionStep.tsx`, `frontend/src/components/RegisterFlow.tsx`, `frontend/src/pages/TutorialPage.tsx`, `frontend/src/demo/mockApi.ts`, `frontend/src/styles/global.css`
- 독후감 `textarea`는 내용이 실제로 넘칠 때만 `overflow-y: auto`가 켜지도록 수정(빈 입력창/플레이스홀더 상태에서 스크롤바 제거).
- 튜토리얼의 `"나중에 할게요"` 버튼을 책 등록 전 단계(`search`, `rate`)에서만 노출하도록 `onStepChange` 연동(결과·해금·독후감·호감도 화면에서 숨김).
- 독후감 `"건너뛰기"` 시 `waiting` 단계로 전환하지 않고 `/demo` 지연도 빼서 `"읽는 중이에요"` 깜빡임 제거.
- `/demo` 독후감 선택지를 장르 그룹별(소설·문학 / 에세이·시 / 인문·과학·역사·경제경영)로 분기해 시·에세이 책에 문장·여운 중심 선택지가 나오도록 개선.

### Task 6. "오늘 읽었어" 기록 및 책갈피 표시 (`631dec3`)
- `frontend/src/pages/BookDetailPage.tsx`, `frontend/src/pages/LobbyPage.tsx`, `frontend/src/styles/global.css`
- `WANT_TO_READ` 상세 페이지의 `ReadingLogBox`에서 초기 로딩 깜빡임 제거, 메모 5자 보너스 안내, 에러 처리, 기록 후 `refresh()` 호출 추가.
- `/demo`에서 메모 입력 → `"오늘 읽었어"` → `호감도 +2 · 장르 +1` 반영 → 새로고침 후 같은 날 재기록 차단(`오늘은 이미 기록했어요. 내일 또 남겨 봐요.`) 확인.
- `Me.bookmarks` 값을 `BookDetailPage`의 `읽는 중` 헤더(`🔖 책갈피 N`)와 `LobbyPage` 상단 바(`🔖 N`)에 작게 표시(390px 세로 화면에서도 넘치지 않게 반응형 간격 조정).

### Task 7. 추천 10권 화면 (`/recommendations`) (`83d588d`)
- `frontend/src/pages/RecommendationsPage.tsx`, `frontend/src/App.tsx`, `frontend/src/api/types.ts`, `frontend/src/api/client.ts`, `frontend/src/pages/ChatRoomPage.tsx`, `frontend/src/components/LibraryShelf3D.tsx`, `frontend/src/pages/LibraryPage.tsx`, `frontend/src/demo/mockApi.ts`, `frontend/src/styles/global.css`
- 백엔드 `GET /api/recommendations` (`RecommendationDtos.RecommendationResponse`) 구조에 맞춰 10권 추천 화면 구현.
- `"요즘 인기"`(2~3권 가로 행)와 `"너한테 맞을 책"`(나머지 그리드)으로 나누고, `unlockData.ts` 장르색으로 카드 강조·장르 태그 표시, 기존 `bookApi.wantToRead`로 `"읽을 책에 담기"` 연동.
- 서재 화면(3D 상단 바 + 2D 대체 화면 `"추천 받기"` 버튼)과 대화 추천 카드(`"추천 더 보기"` 버튼)에서 진입 가능.
- `/demo/mockApi.ts`에 `GET /api/recommendations` 가짜 응답(인기 3권 + 취향 7권) 추가.

### Task 8. 최종 머지·재검증
- `git fetch origin && git merge origin/main` 실행(최신 `main` 반영 완료, 충돌 없음).
- `npm run build` 통과 및 변경 화면 3종 크기 재검증 완료(콘솔 에러 0건).

## 남은 작업 / 막힌 항목
- 없음. (모든 8개 작업 완료, `main` 머지는 하지 않음)

## 저장된 스크린샷 파일명
스크린샷 저장 위치: `C:\Users\SS\.gemini\antigravity\brain\464a79c0-97b6-4aeb-a5c3-fef6c4442c06\screenshots\`

- Task 1:
  - `task1-unlock-quote-844x390.png`
  - `task1-unlock-quote-1280x800.png`
  - `task1-unlock-quote-390x844.png`
- Task 2:
  - `task2-unlock-full-1280x800.png`
  - `task2-story-1280x800.png`
  - `task2-story-844x390.png`
  - `task2-story-390x844.png`
- Task 3:
  - `task3-story-844x390.png`
  - `task3-story-1280x800.png`
  - `task3-story-390x844.png`
- Task 4:
  - `task4-register-844x390.png`
  - `task4-register-1280x800.png`
  - `task4-register-390x844.png`
- Task 5:
  - `task5-reflect-844x390.png`
  - `task5-reflect-1280x800.png`
  - `task5-reflect-390x844.png`
  - `task5-poetry-choices.png`
- Task 6:
  - `task6-readinglog-1280x800.png`
  - `task6-readinglog-844x390.png`
  - `task6-readinglog-390x844.png`
  - `task6-lobby-bookmarks-390x844.png`
- Task 7:
  - `task7-library-rec-btn-844x390.png`
  - `task7-recommendations-844x390.png`
  - `task7-recommendations-1280x800.png`
  - `task7-recommendations-390x844.png`
- Task 8 (최종 재검증):
  - `task8-prologue-844x390.png`
  - `task8-prologue-1280x800.png`
  - `task8-recommendations-844x390.png`
  - `task8-recommendations-390x844.png`
  - `task8-library-1280x800.png`
  - `task8-lobby-1280x800.png`

---

# antigravity/bookmark-shop 작업 요약

- **브랜치**: `antigravity/bookmark-shop` (`main` 미병합)
- **백엔드 (`backend/`)**:
  - `shop/ShopItem.java` 단일 enum 에 상점 항목 4종 정의 (`책갈피 기록장` 무료/활성, `대화 한 번 더` 3/비활성, `로비 배경 바꾸기` 10/비활성, `부원 사복 미리보기` 15/비활성 — 호감도 직접 지급 항목 없음).
  - `shop/BookmarkLog.java` + `BookmarkLogRepository.java`: 책갈피 획득(`+`, `AffectionService.settle` 에서 넘친 호감도 발생 시 자동 기록)·사용(`-`, `ShopService.buyItem`) 이력 저장.
  - `shop/ShopController.java` + `shop/ShopService.java` + `shop/ShopDtos.java`: `GET /api/shop` (보유 수·항목·이력), `POST /api/shop/{id}/buy` (활성 항목만 단일 트랜잭션 내 `UserRepository.spendBookmarks` 원자적 SQL 차감으로 음수 방지, 비활성 항목은 `400 SHOP_ITEM_DISABLED` 반환).
  - `shop/ShopServiceTest.java`: 조회·정상 구매·잔액 부족·비활성 구매·동시 이중 구매 음수 방지 테스트 추가 (`gradlew.bat test` 전체 144개 통과).
- **프론트엔드 (`frontend/`)**:
  - `pages/BookmarkShopPage.tsx` (`/bookmarks`, `App.tsx` 지연 로딩): 로비 상단 책갈피 버튼에서 진입. 보유 수, 안내 문구("이번 주에 호감도가 가득 차면 넘친 만큼 책갈피로 모여요"), 항목 목록(비활성 항목 회색 + "준비 중"), 책갈피 기록장 이력 표시.
  - `layout/layout.json` (`shop.header`, `shop.items`, `shop.history`) + `place()` 배치 적용 (`844×390`, `1280×800`, `390×844` 대응).
  - `api/types.ts`, `api/client.ts` (`shopApi`), `demo/mockApi.ts` (`/api/shop`, `/api/shop/:id/buy` 및 초기 데모 이력/보유 수 지원).
- **검증**:
  - `backend`: `LANG=C.UTF-8 .\gradlew.bat test` 전체 144개 통과.
  - `frontend`: `npm run build` 통과 (`711ms`, precache `475.98 KiB`).
  - 브라우저 `/demo/lobby` → `/demo/bookmarks` (`1280×800`, `844×390`, `390×844`) 콘솔 에러 0건 확인.
