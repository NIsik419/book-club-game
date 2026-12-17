# 백엔드를 무료 호스팅에 올리기

한도·가격은 **2026-12-17 에 찾아본 값**이야. 자주 바뀌니까 가입 전에 링크에서 한 번 더 봐.
속도는 지역 거리로 적은 **대략적인 추정치**고 직접 잰 값이 아니야. 아직 어디에도 실제로 배포해 보진 않았어.

## 비교

| | A. Render + Neon | B. Fly.io + Neon | C. Oracle 무료 서버 + Docker |
|---|---|---|---|
| 서버 무료 한도 | 512MB / 0.1 CPU, 월 750시간 | Free 플랜: 카드 등록 시 월 $5 어치, Machine 최대 3대 (카드 없으면 $1 크레딧만) | Arm 2 OCPU / 12GB (2026년 6월에 절반으로 줄었다는 보고) |
| DB 무료 한도 | Neon: 1GB, 월 100 CU-hour | Neon: 왼쪽과 같음 | 같은 서버에 Postgres 컨테이너 (디스크만큼) |
| 카드 | 가입 화면에서 확인 | **필요** | **필요** (본인 확인) |
| 서버 잠들기 | **15분 무접속이면 잠듦. 깨는 데 약 1분** | 설정하면 잠듦 (깨는 데 JVM 시작 시간). 계속 켜 둬도 되지만 $5 안에서 | 안 잠듦. 대신 7일간 거의 안 쓰면 **서버를 회수**할 수 있음 |
| DB 잠들기 | 5분 무사용이면 잠듦, 첫 쿼리에 1초 안팎 | 왼쪽과 같음 | 없음 |
| 한국에서 속도 (추정) | 싱가포르, 왕복 70~100ms | 싱가포르 70~100ms. 도쿄는 30~50ms 지만 Neon 에 도쿄가 없어서 DB 왕복이 늘어남 | 서울/춘천 리전이면 20ms 안쪽 |
| 손이 가는 정도 | 적음 (클릭 위주) | 중간 (CLI) | 많음 (리눅스, HTTPS, 백업, 업데이트 직접) |
| 돈 나갈 위험 | 낮음 | 있음 ($5 넘기면 과금) | 낮음 (Always Free 자원만 만들 때) |

출처: [Render FAQ](https://render.com/docs/faq) · [Render free](https://render.com/docs/free) · [Neon 플랜](https://neon.com/docs/introduction/plans) · [Neon 리전](https://neon.com/docs/introduction/regions) · [Fly.io 요금](https://docs.fly.io/about/pricing) · [Oracle Always Free](https://docs.oracle.com/en-us/iaas/Content/FreeTier/resourceref.htm) · [Oracle 한도 축소 보도](https://www.infoq.com/news/2026/07/oracle-cloud-free-tier-limits/) (Oracle 공식 문서와 숫자가 다를 수 있으니 콘솔에서 확인)

## 환경변수

Docker 이미지는 `prod` 프로필이 기본으로 켜져 있어. 값은 호스팅의 환경변수/Secrets 화면에만 넣고 커밋하지 마.

| 이름 | 필수 | 값 |
|---|---|---|
| `DB_URL` | O | `jdbc:postgresql://<호스트>/<DB이름>?sslmode=require` (Neon 이 주는 `postgresql://user:pw@...` 를 그대로 넣으면 안 됨. 앞에 `jdbc:`, user/pw 는 빼서 아래 두 칸에) |
| `DB_USERNAME` | O | DB 사용자 |
| `DB_PASSWORD` | O | DB 비밀번호 |
| `JWT_SECRET` | O | 32바이트 이상 랜덤 값 (`openssl rand -base64 48`). 없으면 서버가 안 뜸. 바꾸면 전원 로그아웃 |
| `CORS_ALLOWED_ORIGINS` | O | 프론트 주소, 쉼표로 여러 개. 예: `https://book-club-game.<계정>.workers.dev`. 없으면 서버는 떠도 브라우저 요청이 막힘 |
| `BOOK_PROVIDER` | | `stub`(기본) 또는 `kakao` |
| `KAKAO_REST_KEY` | kakao 일 때 | 카카오 REST 키. `kakao` 인데 비어 있으면 서버가 안 뜸 |
| `LIBRARY_PROVIDER` | | `stub`(기본) 또는 `data4library` |
| `LIBRARY_API_KEY` | data4library 일 때 | 정보나루 키. 하루 500건 이상 부르려면 서버 IP 등록 필요 ([아래](#정보나루-서버-ip-등록)) |
| `LLM_API_KEY` | | Gemini 무료 티어 키. 없으면 고정 답장(stub) |
| `PORT` | | 기본 8080. Render 는 알아서 넣어 줌 |
| `JAVA_TOOL_OPTIONS` | | 기본 `-XX:MaxRAMPercentage=75 -XX:+ExitOnOutOfMemoryError`. **512MB 짜리에선 75 를 60 으로** 낮추는 걸 추천 (힙 밖 메모리 자리) |
| `DB_POOL_SIZE` | | DB 연결 수, 기본 5 |
| `TZ` | | 이미지 기본 `Asia/Seoul`. **바꾸지 마** (하루 제한·독서 기록 날짜가 이걸 따름) |

### 호출 제한

기본값 그대로 쓰면 되고, 바꾸고 싶을 때만 환경변수로 넣어. 전부 서버 메모리에 세기 때문에 **재시작하면 (Render 가 잠들었다 깨도) 0 부터** 다시 세.

| 환경변수 | 설정 키 | 기본 | 뜻 | 넘치면 |
|---|---|---|---|---|
| `LLM_GLOBAL_RPM` | `llm.global-rpm` | 12 | 서버 전체 LLM 호출, 분당 (Gemini 무료 한도 15) | 429 `LLM_BUSY` |
| `LLM_USER_RPM` | `llm.user-rpm` | 3 | 1인 LLM 호출(대화 + 독후감 답장 합산), 분당 | 429 `RATE_LIMITED` |
| `LLM_USER_DAILY` | `llm.user-daily` | 60 | 1인 LLM 호출, 하루 (한국 시간 자정에 초기화) | 429 `RATE_LIMITED` |
| `AUTH_RPM` | `rate-limit.auth-rpm` | 10 | 로그인 + 회원가입 합산, IP당 분당 | 429 `RATE_LIMITED` |
| `CLIENT_IP_HEADER` | `rate-limit.client-ip-header` | `CF-Connecting-IP` | 클라이언트 IP 를 읽는 헤더. 없으면 접속 IP | |

- 429 본문: `{"code":"LLM_BUSY","retryAfterSec":24,"message":"..."}`. Gemini 가 429 를 줘도 같은 `LLM_BUSY`.
- **독후감은 거절되지 않아.** LLM 한도에 걸리면 독후감은 저장되고 답장만 "그 책 어땠어?" 기본 선택지로 나감.
- `CLIENT_IP_HEADER` 는 Render 와 cloudflared 터널(둘 다 Cloudflare 뒤)에선 그대로 두면 돼. **Cloudflare 를 안 거치는 서버(예: Oracle + Caddy)에선 이 헤더를 누구나 지어낼 수 있으니** 프록시가 덮어쓰는 헤더 이름으로 바꿔.

헬스체크 주소는 어디든 `/actuator/health`. 프로세스가 응답하는지만 보고 DB·카카오·정보나루·LLM 은 안 봐.

**인스턴스는 1대로.** LLM 호출 5초 간격 제한이 메모리에 있어서 2대면 무료 한도를 두 배 속도로 써.

## 설정 순서

### A. Render + Neon

1. [neon.com](https://neon.com) 에서 프로젝트 생성, 리전 **Singapore** (나중에 못 바꿈). 연결 정보 확인.
2. [render.com](https://render.com) → New → Web Service → 이 GitHub 저장소.
3. Root Directory `backend`, Language `Docker`, Region **Singapore**, Instance Type `Free`.
4. Environment 에 위 표의 값 입력. `JAVA_TOOL_OPTIONS` = `-XX:MaxRAMPercentage=60 -XX:+ExitOnOutOfMemoryError`.
5. Health Check Path = `/actuator/health`.
6. 배포 후 `https://<이름>.onrender.com/actuator/health` 가 `{"status":"UP"}` 인지 확인. 0.1 CPU 라 첫 시작은 몇 분 걸릴 수 있음.
7. 아래 "프론트 연결".

### B. Fly.io + Neon

1. Neon 은 A-1 과 같음.
2. `flyctl` 설치, `fly auth login`, 카드 등록.
3. `cd backend` → `fly launch --no-deploy` (리전 `sin`, Postgres 는 만들지 않음, internal port `8080`, 512MB).
4. 비밀값은 `fly secrets set`, 나머지는 `fly.toml` 의 `[env]`. 셸 기록에 키가 남지 않게 `fly secrets import < 파일` 도 가능 (그 파일은 저장소 밖에).
5. `fly.toml` 에 `/actuator/health` http 체크 추가.
6. `fly deploy --ha=false` (`--ha=false` 가 없으면 2대 만듦).
7. 대시보드에서 사용량이 $5 안인지 확인. 아래 "프론트 연결".

### C. Oracle 무료 서버 + Docker

1. OCI 가입, 홈 리전 서울 또는 춘천 (나중에 못 바꿈). `VM.Standard.A1.Flex`, Ubuntu. 자리가 없어서 생성이 안 될 때가 있음.
2. 서버에 Docker 설치, 저장소 clone, `docker build -t bookclub-backend backend`.
3. Docker 네트워크를 만들고 `postgres:16-alpine` 을 볼륨과 함께 실행. 5432 는 밖에 열지 않음.
4. 환경변수는 저장소 밖 파일(`chmod 600`)에 적고 `docker run -d --restart unless-stopped --env-file <파일> --network <네트워크> -p 127.0.0.1:8080:8080 bookclub-backend`.
5. **HTTPS 필수** (프론트가 https 라 http 백엔드는 브라우저가 막음). 도메인 + Caddy, 또는 도메인 + cloudflared named tunnel.
6. `pg_dump` 백업을 cron 으로. 무료 서버는 사라질 수 있음.
7. 아래 "프론트 연결".

PC 에 쌓인 데이터를 가져가려면 어느 조합이든 첫 배포 전에 로컬 DB 를 `pg_dump` 해서 새 DB 에 넣으면 돼.

## Render Blueprint로 올리기

위 A 를 저장소의 `render.yaml` 로 하는 방법. 서비스 종류·리전·헬스체크는 파일에 다 있어서 값만 넣으면 돼.
`render.yaml` 이 **main 에 있어야** Render 가 기본 설정으로 찾아.

### 1. Neon DB 만들고 연결 문자열 바꾸기

[neon.com](https://neon.com) → New Project → Region **AWS Asia Pacific (Singapore)** → Connect. Connection pooling 은 끄고 복사해.

Neon 이 주는 문자열을 세 칸으로 나눠 (아래는 가짜 값):

```text
Neon 이 주는 것
postgresql://neondb_owner:npg_EXAMPLE@ep-cool-name-123456.ap-southeast-1.aws.neon.tech/neondb?sslmode=require&channel_binding=require
             └─ 사용자 ─┘ └─ 비번 ──┘ └──────────────── 호스트 ────────────────────────┘ └DB┘

Render 에 넣는 것
DB_URL      = jdbc:postgresql://ep-cool-name-123456.ap-southeast-1.aws.neon.tech/neondb?sslmode=require
DB_USERNAME = neondb_owner
DB_PASSWORD = npg_EXAMPLE
```

- 앞에 `jdbc:` 를 붙이고, `사용자:비번@` 는 URL 에서 빼.
- `?sslmode=require` 는 남기고 `&channel_binding=require` 는 지워 (JDBC 드라이버는 이 이름을 안 씀).

### 2. Blueprint 만들기

1. [dashboard.render.com](https://dashboard.render.com) → **New** → **Blueprint** → 이 GitHub 저장소 연결.
2. Render 가 `render.yaml` 을 읽고 빈 칸을 물어봐:

| 칸 | 넣을 값 |
|---|---|
| `DB_URL` `DB_USERNAME` `DB_PASSWORD` | 1번에서 나눈 값 |
| `JWT_SECRET` | 새 랜덤 값. PowerShell: `$b = New-Object byte[] 48; [Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($b); [Convert]::ToBase64String($b)` |
| `CORS_ALLOWED_ORIGINS` | 지금 게임을 여는 프론트 주소. `https://...` 까지, 뒤에 경로 없이 |
| `KAKAO_REST_KEY` | 카카오 REST 키. **비우면 서버가 안 떠** (`BOOK_PROVIDER=kakao` 라서) |
| `LIBRARY_API_KEY` | 정보나루 키. 비워도 뜨고, 추천이 카카오로만 돎 |
| `LLM_API_KEY` | Gemini 무료 티어 키. 비워도 뜨고, 대화가 고정 답장이 됨 |

3. **Deploy Blueprint**. 무료 인스턴스라 첫 빌드와 시작은 몇 분 걸릴 수 있어.

Render 는 `sync: false` 칸을 **처음 만들 때만** 물어봐. 나중에 고치려면 서비스 → Environment 에서 직접.
연결된 뒤에는 main 에 push 될 때 백엔드도 Render 가 다시 배포해.

### 3. 프론트를 Render 주소로 돌리기

1. Render 서비스 페이지 위쪽의 주소를 복사 (`https://book-club-backend.onrender.com` 꼴. 이름이 겹치면 뒤에 글자가 붙음).
2. Cloudflare 대시보드 → **Workers & Pages** → `book-club-game` → **Settings** → **Build** → **Variables and secrets** → `VITE_API_BASE` 를 그 주소로. (Worker 런타임용 Variables 칸이 아님)
3. **Deployments** 에서 최근 빌드를 다시 돌리거나 main 에 push. `VITE_API_BASE` 는 빌드할 때 박혀서 **재배포해야 바뀜**.

### 4. 배포 후 확인할 것

- [ ] **health**: `https://<Render 주소>/actuator/health` → `{"status":"UP"}`
- [ ] **로그인**: 게임에서 회원가입 → 로그아웃 → 로그인. (새 DB 라 PC 에서 쓰던 계정은 없음.) 연결이 안 되면 `CORS_ALLOWED_ORIGINS` 와 `VITE_API_BASE` 부터
- [ ] **책 검색**: 아무 제목이나 검색해서 실제 책과 표지가 나오는지 (카카오 키)
- [ ] **추천**: 추천 10권이 뜨는지. Render Logs 에 정보나루 실패가 반복되는지도 봐 (화면은 카카오로 대신 채워서 멀쩡해 보일 수 있음)
- [ ] **채린 카드 그림**: 채린 1·2·5단계 카드를 가진 계정으로 도감을 열어 그림이 나오는지. 새 계정이면 먼저 파일만: `https://<프론트 주소>/assets/heroines/chaerin/standing.webp`, `.../unlock.webp`
- [ ] **잠들었다 깨기**: 15분 넘게 두었다가 다시 열어서 1분 안팎 뒤에 들어가지는지

### 정보나루 서버 IP 등록

2026-12-17 에 공식 페이지에서 확인한 것:

- **하루 500건 이상 부르면 서버 IP 등록이 필요해.** [회원가입 페이지](https://data4library.kr/joinPage): "1일 500건 이상 API 호출시에는 서버의 IP 등록이 필요합니다." IP 는 세미콜론으로 구분해 최대 3개.
- [2017-03-29 공지](https://data4library.kr/noticeV?cn=88): IP 가 등록되지 않은 1일 500건 이상 호출은 제한.
- [2023-11-10 공지](https://www.data4library.kr/noticeV?cn=194): IP 를 등록해도 2023-11-20 부터 1일 30,000건 제한.
- [API 매뉴얼 PDF](https://www.data4library.kr/downloadApiManual) 에는 IP 얘기가 없어.

모르는 것: 500건을 넘겼을 때 정확히 어떤 응답이 오는지, Render 무료 인스턴스의 나가는 IP 를 3개 안에 등록할 수 있는지 (무료 인스턴스는 전용 고정 IP 가 아님).
이 게임이 하루 500건 밑이면 등록 없이 써도 되고, 막히면 서버가 카카오로만 추천해.

## 정보나루 데이터 채우기 (배포 서버용)

Render 싱가포르에서는 `data4library.kr` 이 타임아웃 나. 그래서 정보나루는 **한국 PC 에서 주 1회** 부르고, 서버는 Neon DB 에 저장된 것만 읽어.

```text
한국 PC  scripts/library-import.ps1  →  정보나루 호출  →  Neon (library_* 테이블)
Render   LIBRARY_PROVIDER=db         →  Neon 에서 읽기만. 없으면 카카오·키워드 fallback
```

### 1. `backend/.env.import` 만들기

스크립트를 돌릴 폴더의 `backend/` 안에. `.gitignore` 의 `.env.*` 에 걸려서 커밋되지 않아. DB 세 줄은 Render 에 넣은 값과 같아.

```properties
DB_URL=jdbc:postgresql://<Neon 호스트>/<DB 이름>?sslmode=require
DB_USERNAME=<Neon 사용자>
DB_PASSWORD=<Neon 비밀번호>
LIBRARY_API_KEY=<정보나루 키>
```

### 2. 한 번 직접 돌려 보기

저장소 최상위에서:

```powershell
powershell -ExecutionPolicy Bypass -File scripts\library-import.ps1
```

- 게임 서버는 안 뜨고, `library_` 로 시작하는 테이블만 만들고 채운 뒤 요약을 찍고 끝나. 출력은 `backend\build\library-import.log` 에도 남아.
- 받는 것: 인기대출 23회(최근 30일 KDC 5개 + 1년 KDC 6개 × 3쪽), 서재에 있는 책 중 아직 없는 상세·키워드(권당 2회), 누구든 4점 이상 준 책의 마니아 추천(권당 1회).
- 호출은 1초 간격, **하루(한국 시간) 450회에서 멈춰.** 횟수는 DB 에 세니까 같은 날 다시 돌려도 이어서 셈. 다른 곳(로컬 서버 등)에서 같은 키로 부른 건 안 세져.
- 실패한 호출은 건너뛰고(10번 연속이면 중단) 요약에 나와. 인기대출은 KDC 묶음을 다 받았을 때만 갈아끼워서, 실패해도 지난주 데이터가 남아.
- 종료 코드: `0` 전부 성공, `1` 일부 실패하거나 중간에 멈춤, `2` 시작 못 함.

### 3. Render 환경변수 바꾸기

1. [dashboard.render.com](https://dashboard.render.com) → `book-club-backend` → **Environment**.
2. `LIBRARY_PROVIDER` 를 `data4library` → `db` → **Save, rebuild, and deploy**. 이 코드가 main 에 들어간 뒤에 (이전 코드는 `db` 를 몰라서 안 떠).
3. `render.yaml` 에도 `db` 로 적혀 있어서 Blueprint sync 때 되돌아가지 않아.
4. `LIBRARY_API_KEY` 는 서버에 더 필요 없어서 지워도 돼.

### 4. Windows 작업 스케줄러로 주 1회

PowerShell 에 한 줄. 월요일 오전 10시, 경로는 main 폴더 기준이라 다르면 바꿔:

```powershell
schtasks /Create /TN "BookClubLibraryImport" /SC WEEKLY /D MON /ST 10:00 /TR "powershell -NoProfile -ExecutionPolicy Bypass -File C:\Users\<이름>\Downloads\book-club-game\book-club-game\book-club-game\scripts\library-import.ps1"
```

- 지금 바로 시험: `schtasks /Run /TN "BookClubLibraryImport"` 후 `backend\build\library-import.log` 확인.
- 지우기: `schtasks /Delete /TN "BookClubLibraryImport"`.
- 그 시각에 PC 가 켜져 있고 로그인돼 있어야 돌아. 놓친 주는 따로 따라잡지 않으니까 그때는 2번처럼 직접.

## 프론트 연결 (API 주소 바꾸는 곳)

API 주소는 `VITE_API_BASE` 하나야. 읽는 곳은 `frontend/src/api/client.ts`, **빌드할 때** 박혀.

1. Cloudflare 대시보드 → Workers & Pages → `book-club-game` → Settings → **Build** → Variables and secrets. (Worker 의 런타임 Variables 가 아니라 Build 쪽)
2. `VITE_API_BASE` = `https://<백엔드 주소>` (끝에 `/api` 안 붙여도 됨).
3. **다시 빌드·배포**해야 반영됨. 값만 바꾸면 안 바뀜.
4. 백엔드의 `CORS_ALLOWED_ORIGINS` 에 프론트 주소가 들어 있는지 확인.

## 추천

**A. Render + Neon (둘 다 싱가포르)**: 과금 걱정과 관리할 게 제일 적어. 오랜만에 들어올 때 1분 기다리는 게 거슬리면 그때 C 로.
