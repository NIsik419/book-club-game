# 책 동아리 스크립트 파일

장면 하나 = JSON 파일 하나. 이 폴더가 원본이고, 프론트 빌드 때 번들에 같이 들어가 `src/lib/script.ts` 가 읽어. 대사만 고치려면 여기 JSON 만 고치고 다시 빌드하면 돼.

```
prologue.json            서하 프롤로그
tutorial.json            첫 책 등록 튜토리얼 말풍선 (키별 한 줄)
first_meet/{code}.json   부원 첫 만남 (code = 이미지 폴더 이름: chaerin, ara, jiwoo, soeun, history, otaku, business)
```

## 장면 형식

```json
{
  "id": "first_meet.chaerin",
  "type": "first_meet",            // prologue | tutorial | first_meet
  "heroine": "chaerin",            // 이 장면 주인공 (배경에 서 있는 그림)
  "background": "clubroom_evening",// clubroom_day | clubroom_evening | stacks, 없으면 CSS 방
  "title": "한채린 (추리): 동아리방의 셜록",
  "lines": [ ... ],
  "hook": { "title": "그리고 아무도 없었다", "author": "애거사 크리스티", "query": "그리고 아무도 없었다" }
}
```

### 한 줄 (line)

| 모양 | 뜻 |
|---|---|
| `{"speaker": "chaerin", "expr": "smile", "text": "..."}` | 부원 대사. `expr` 표정, 없으면 normal |
| `{"speaker": "chaerin", "name": "???", ...}` | 이름 가림 (자기소개 전). 이름칸만 ??? 로 |
| `{"speaker": null, "text": "..."}` | 나레이션 (이름칸 없음, 그림 유지) |
| `{"speaker": "player", "text": "..."}` | 주인공 대사 (그림 바뀌지 않음, 이름칸은 닉네임 또는 "나") |
| `{"choice": [{"text": "선택지", "lines": [ ... ]}, ...]}` | 선택지. 고른 쪽 `lines` 재생 후 다음 줄로 합류. 지금은 분위기용, 호감도 영향 없음 |

### 치환자
- `{nickname}` 가입 닉네임
- `{bookTitle}` 방금 등록해서 해금을 일으킨 책 제목 (첫 만남 장면만)

### 표정 (expr) → 그림 파일
`heroines/{code}/standing_{expr}.png` 를 찾고, 없으면 `standing.png`. 그래서 지금은 표정 그림이 하나도 없어도 다 돌아가.

| expr | 쓰는 부원 |
|---|---|
| normal | 전원 (기본 그림) |
| smile | 전원 |
| surprised | 전원 |
| shy | 전원 (볼 홍조) |
| serious | 전원 |
| tired / excited | 만화 부원 전용 (이미 있는 standing_tired / standing_excited) |

### hook
장면 끝 추천 책. 채팅 추천 카드처럼 "읽을 책에 담기" 버튼으로 쓰면 돼. `query` 로 알라딘 검색. 스텁 모드 샘플 책과 제목이 같게 골라 둠 (만화 부원은 『귀멸의 칼날』).

### tutorial.json
`bubbles` 키: intro, search, select, rate, result, result_literature, result_unmapped, done, skip. 지금 `TutorialPage` 의 guide(search/rate/result)를 이 파일로 바꾸면 돼.

## 게임에서 쓰는 곳
- `ProloguePage` → `prologue.json` (끝나면 튜토리얼로)
- `TutorialPage` → `tutorial.json` 말풍선 (검색 전 intro+search, 고른 뒤 select+rate, 결과 result / result_literature / result_unmapped, 끝 done, 건너뛰기 skip)
- 해금 연출 뒤 `UnlockEvent` → `first_meet/{code}.json`, 프로필의 "첫 만남 다시 보기"도 같은 파일 (서하는 프롤로그)
- 장면 끝 `hook` 은 "읽을 책에 담기" 카드: `query` 로 검색해서 제목이 맞는 책을 읽을 책에 담음 (추천인 = 그 부원)
- 이름칸은 서버의 부원 이름에서 성을 뗀 것 (윤서하 → 서하). 이름 미정 부원은 서버 이름 그대로
- 파일이 없는 부원은 서버 `DataSeeder` 의 옛 "화자|대사" 줄로 재생
- 선택지는 아직 호감도 영향 없음
