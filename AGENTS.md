# AGENTS.md — 이 저장소에서 일하는 에이전트 공통 규칙

Claude Code(계정 2개)와 Google Antigravity(Gemini)가 같이 이 파일을 읽어. 규칙은 여기 한 곳에만 쓰고, `CLAUDE.md` 는 이 파일을 불러오기만 해.
자세한 구조·API·환경변수는 `README.md` 를 봐.

## 프로젝트

- 책 동아리 미연시 + 수집형 웹앱. `backend/` = Spring Boot 3.5 (Java 21, Gradle), `frontend/` = React 19 + Vite + TypeScript.
- 프론트는 Cloudflare Worker(`frontend/wrangler.jsonc`, GitHub 연결 Workers Builds). 백엔드는 지금은 PC + cloudflared 터널.
- 설계 메모: `claude-handoff/claude-handoff/`, LLM 비교 스크립트: `tools/llm-compare/`.

## 빌드 · 테스트

```bash
cd backend && LANG=C.UTF-8 ./gradlew test   # 한글 문자열 테스트라 LANG=C.UTF-8 필요 (Windows는 gradlew.bat test)
cd frontend && npm ci && npm run build       # tsc -b && vite build
```

- 테스트는 `application-test.yml` 이 LLM·책 카드를 stub 으로 고정해서 키 없이 돌아. 외부 API 호출하는 테스트 만들지 말 것.
- 커밋 전에 바꾼 쪽(backend/frontend) 테스트·빌드는 꼭 돌려 보고, 결과를 보고에 적어.

## 브랜치 · 머지

- **main 에 직접 커밋·push 금지.** 일은 항상 브랜치에서 (`feat/...`, `fix/...`, 도구별이면 `claude/...`, `antigravity/...`).
- 도구(계정)마다, 작업마다 브랜치를 따로 써. 다른 에이전트가 열어 둔 브랜치는 건드리지 말 것.
- main 에는 Jimin 이 "main에 합쳐" 처럼 말했을 때만 머지/PR 머지. main push = 프론트 배포라서 특히 조심.
- 같은 파일을 두 에이전트가 동시에 고치지 않게, 시작할 때 어떤 파일 건드리는지 브랜치 설명이나 커밋에 남겨.

## 폴더 · main 따라가기

- PC 폴더는 git worktree 로 나눠 씀: `book-club-game` = main(Claude 1), `bcg-claude2` = Claude 2, `bcg-ag` = Antigravity. 남의 폴더에서 작업하지 말 것.
- **작업 시작 전:** 내 폴더·내 브랜치에서 `git fetch origin` → `git merge origin/main`.
- **main 이 바뀌었다고 들으면:** 하던 거 커밋하고 같은 걸 다시 한 뒤에 이어서.
- **main 에 합치기 직전:** 한 번 더 `git merge origin/main` → 충돌 풀고 → 바꾼 쪽 테스트·빌드 다시 돌린 다음 합치기.
- 충돌이 다른 에이전트 작업이랑 겹치면 마음대로 지우지 말고 Jimin 에게 물어보기.

## 기본 역할 분담 (Jimin 이 바꿀 수 있음)

- Claude Code: 백엔드·게임 로직, 테스트, 코드 리뷰.
- Antigravity: 프론트 화면 작업, 브라우저로 화면 확인(폰 가로 844x390 포함).

## 비밀값

- `LLM_API_KEY`, `KAKAO_REST_KEY`, `LIBRARY_API_KEY`, `JWT_SECRET` 등은 환경변수나 `backend/.env` 에만. `.env` 는 gitignore 돼 있음.
- 키를 커밋·로그·예외 메시지·채팅·이슈에 절대 넣지 말 것. 예시는 `backend/.env.example` 에 빈 값으로만.

## LLM

- Gemini **무료 티어**, `gemini-3.5-flash-lite` 만. 유료 결제 연결, 다른 모델로 바꾸기 금지(바꾸려면 Jimin 에게 먼저 물어보기).
- 호출 시작 간격 5초 이상 (`GeminiApi` 가 지킴, 5초 밑으로 내리지 말 것).
- LLM 은 대사와 선택지만 만든다. 호감도는 서버가 말투 태그로 정한다(`affection/AffectionPolicy`). 호감도는 절대 깎이지 않음(최소 +1).
- 말투 시트(`v2-prompts.md`)를 고치면 `backend/src/main/resources/llm/persona/*.txt` 도 같이 (`PromptBuilderTest` 가 확인).
- 정보나루 `bookImageURL` 은 저장·프롬프트 입력 금지. 표지는 카카오 `thumbnail` 만.

## 캐릭터 · 그림

- 부원(히로인)은 전원 성인(20세, 대학 동아리). 교복 느낌 옷이어도 몸매 강조 없이.
- 그림은 `frontend/public/assets/heroines/{코드}/` (코드표는 README).

## 데모

- `/demo` 는 백엔드 없이 `frontend/src/demo/` 의 가짜 데이터(localStorage)로 돈다. 프론트 고칠 때 데모가 계속 동작하는지 확인하고, 새 API 를 쓰면 `demo/mockApi.ts` 도 맞춰 줘.

## 완료 조건

- 프론트: `cd frontend && npm run build` 통과
- 백엔드: `cd backend && LANG=C.UTF-8 ./gradlew test` 통과 (Windows는 `gradlew.bat test`)
- UI를 바꿨으면 Playwright로 `844x390`, `1280x720` 스크린샷 찍어서 확인
- 브라우저 콘솔 에러가 있으면 완료 아님
- UI 작업 전에는 .claude/skills/pixijs/SKILL.md 와 .claude/skills/impeccable/SKILL.md 를 직접 열어 읽고 따를 것 (Antigravity 포함)

## 보고

- 끝나면 짧게: 무슨 브랜치에 뭘 바꿨는지, 테스트/빌드 결과, main 에 합칠지 물어보기.

## graphify

이 저장소에는 `graphify-out/` 에 지식 그래프가 있어 (god node, 커뮤니티 구조, 파일 간 관계). `graphify-out/` 는 gitignore 라서 각자 로컬에서 만들어 써 (`/graphify .`).

- `graphify-out/graph.json` 이 있으면, 코드 질문에서 첫 grep·검색·소스 파일 읽기 전에 `graphify query "<질문>"` 부터 돌려. 서브에이전트 프롬프트에도 이 규칙을 넣어. 그래프나 앞선 읽기로 위치가 잡힌 줄만 원본 파일로 읽어. 관계는 `graphify path "<A>" "<B>"`, 개념은 `graphify explain "<개념>"`, 마크다운 제목 아래 내용은 `graphify section "<제목>"`.
- `graphify-out/wiki/index.md` 가 있으면 전체 탐색은 원본 소스 대신 그걸 써.
- `graphify-out/GRAPH_REPORT.md` 는 전체 구조 리뷰할 때, 또는 query/path/explain 으로 부족할 때만 읽어.
- 코드를 고친 뒤엔 `graphify update .` 로 그래프를 갱신해 (AST 만, API 비용 없음).
