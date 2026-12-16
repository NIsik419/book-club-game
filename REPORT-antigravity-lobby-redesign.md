# 보고: antigravity/lobby-redesign (메인 에이전트용)

브랜치: `antigravity/lobby-redesign` (origin/main `d81e9da` 기준). main 에는 합치지 않음.
범위: frontend 만. 백엔드 변경 없음.

## 배경
Jimin 이 "로비가 이상해 보인다"고 함. 원인 후보 3가지를 보고 순서대로 개선하기로 함.
1. 뒤쪽에 앉은 부원이 허벅지에서 잘려 바닥 위에 떠 보임 (가장 큰 원인)
2. 하단/상단 메뉴가 OS 이모지에 밝은 크림색이라 배경과 안 어울림
3. 스탠딩 그림 색감이 노을빛 배경보다 하얗고 쨍함

## 이번에 바꾼 것 (코드 완료, 빌드 통과, 브라우저 확인은 아직)
| 파일 | 내용 |
|---|---|
| `components/NavIcons.tsx` (신규) | 홈/서재/＋/부원/대화/열린 책/책갈피/설정 SVG 아이콘 |
| `components/BottomNav.tsx` | 이모지를 SVG 아이콘으로 교체 |
| `pages/LobbyPage.tsx` | 앉은 부원(`lobby.seat1~7`) 제거 → 원형 초상화 핀 "동아리방" 독(`lobby.membersDock`)으로 교체. 상단바 이모지를 SVG 로. 확대 화면(`HeroineFocus`)이 열리면 `.is-focused` 로 뒤쪽 메인 캐릭터·말풍선·독 숨김 |
| `layout/layout.json` | `lobby.seat*` 삭제, `lobby.membersDock` 추가, 상단바·하단바 크기/위치 조정 (3개 프로필 모두) |
| `styles/global.css` | 로비·3D 서재 하단바/상단바를 다크 우드+골드 톤으로 통일. 핀 스타일, 말풍선 양피지 톤, 스탠딩 노을빛 보정(sepia/brightness/drop-shadow), 폰 가로용 축소값 |

## 빌드
- `cd frontend && npm run build` 통과 (precache 466 KiB).
- 출력에 `NativeCommandError` 처럼 보이는 줄이 있는데 vite 의 500 kB 청크 경고가 stderr 로 나온 것뿐이고, 종료 코드는 0.

## 아직 안 한 것 (다음 에이전트/세션에서)
- **브라우저 확인 전혀 안 함**: `/demo/lobby` 를 844x390, 1280x800, 390x844 에서 열어 콘솔 에러·겹침 확인하고 스크린샷 남기기.
- 확인할 것:
  - `lobby.membersDock` 이 상단바·하단바·말풍선·메인 캐릭터와 안 겹치는지 (특히 세로 390x844 는 `top: 66px` 로 왼쪽 위에 둠)
  - 하단바 `width` 를 줄였는데(폰 440px / 데스크탑 520px / 세로 366px) 5개 탭이 잘 들어가는지
  - 다른 화면(`library`, `members` 등)의 하단바가 라이트 톤 그대로인지. `.app-frame:has(.lobby|.library-3d)` 일 때만 다크 톤이어야 함
  - `.nav-register` 가 SVG `+` 로 바뀐 뒤 위치/크기
  - 핀 안 얼굴 크롭(`object-position: 50% 10%`)이 서하/아라 등 스탠딩 그림에서 얼굴 중심으로 나오는지
  - 데모 `/demo` 에서 합류한 부원이 2명 이상일 때 독 레이아웃
- 안 쓰게 된 것: `lib/lobbySlots.ts` 의 `SEAT_Z` 와 `.lobby-member.seat` 관련 CSS 는 이제 쓰이지 않음. 확인 후 정리 가능 (이번엔 안 지움).
- `lobby.seat*` 를 layout.json 에서 지웠으므로 `?edit=1` 편집기에서는 독(`lobby.membersDock`)만 보임.

## Jimin 이 직접 만들거나 고쳐볼 그림/화풍 목록 (코드로 해결 안 되는 것)
1. **부원별 상반신/얼굴 초상화**: 지금 핀은 스탠딩 그림을 얼굴만 잘라 씀. 원형용으로 `assets/heroines/{code}/portrait.webp` (정사각, 얼굴 중심) 를 따로 만들면 크롭이 깔끔해짐. 성인(20세) 기준, 몸매 강조 없이.
2. **앉은 포즈 `sitting.webp`** 또는 전신 일러스트: 지금은 앉은 그림이 없어서 독으로 대체함. 방 안에 같이 앉히고 싶으면 의자·소파 뒤로 가려지는 전경 레이어(가구 PNG/WebP)도 필요.
3. **스탠딩 그림 조명 통일**: 서하 등은 흰색 쨍한 조명이라 노을 역광 배경과 조금 다름. 재생성하거나 림라이트(주황) 를 넣은 버전이 있으면 CSS 보정 없이 자연스러움.
4. **로비 배경 `clubroom.webp`**: 캐릭터 그림과 선 굵기·채도가 약간 다름. 같은 화풍으로 다시 뽑거나 캐릭터 쪽 채도를 맞추는 쪽 중 선택.
5. **HUD 장식 에셋(선택)**: 상단 프로필 아이콘(`top-avatar`)을 책 아이콘 대신 플레이어 아바타로, 하단 탭용 일러스트 아이콘 세트.

## 규칙 확인
- 새 요소의 위치/크기는 전부 `layout.json` + `place()` 로 처리 (CSS 에 새 절대 위치를 직접 박지 않음).
- 외부 API 호출·키 변경 없음.
- main 에 직접 커밋/푸시하지 않음. 합치기는 Jimin 이 "합쳐" 라고 할 때만.
