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
| `LIBRARY_API_KEY` | data4library 일 때 | 정보나루 키. 정보나루에 서버 IP 등록이 필요한지 확인 |
| `LLM_API_KEY` | | Gemini 무료 티어 키. 없으면 고정 답장(stub) |
| `PORT` | | 기본 8080. Render 는 알아서 넣어 줌 |
| `JAVA_TOOL_OPTIONS` | | 기본 `-XX:MaxRAMPercentage=75 -XX:+ExitOnOutOfMemoryError`. **512MB 짜리에선 75 를 60 으로** 낮추는 걸 추천 (힙 밖 메모리 자리) |
| `DB_POOL_SIZE` | | DB 연결 수, 기본 5 |
| `TZ` | | 이미지 기본 `Asia/Seoul`. **바꾸지 마** (하루 제한·독서 기록 날짜가 이걸 따름) |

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

## 프론트 연결 (API 주소 바꾸는 곳)

API 주소는 `VITE_API_BASE` 하나야. 읽는 곳은 `frontend/src/api/client.ts`, **빌드할 때** 박혀.

1. Cloudflare 대시보드 → Workers & Pages → `book-club-game` → Settings → **Build** → Variables and secrets. (Worker 의 런타임 Variables 가 아니라 Build 쪽)
2. `VITE_API_BASE` = `https://<백엔드 주소>` (끝에 `/api` 안 붙여도 됨).
3. **다시 빌드·배포**해야 반영됨. 값만 바꾸면 안 바뀜.
4. 백엔드의 `CORS_ALLOWED_ORIGINS` 에 프론트 주소가 들어 있는지 확인.

## 추천

**A. Render + Neon (둘 다 싱가포르)**: 과금 걱정과 관리할 게 제일 적어. 오랜만에 들어올 때 1분 기다리는 게 거슬리면 그때 C 로.
