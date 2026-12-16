"""호감도·장르 점수 속도 시뮬레이션 (탐색용).

실제 규칙은 backend PacingPolicy 에 있고, PacingSimulationTest 가 같은 독자 유형으로 표를 다시 찍는다.
이 스크립트는 숫자 후보를 여러 개 돌려 보고 고르는 데 썼다:  python3 tools/pacing-sim/sim.py
"""
import itertools, math

STAGES = [10, 25, 45, 70, 100]

# 독자 유형: 다 읽는 날, 읽는 중 기록하는 날, 그 부원과 채팅하는 날, 독후감 원래 점수(말투×적합도×성의)
def reader(kind):
    days = range(0, 400)
    if kind == "light":      # 한 달에 1권, 기록 주 2번, 채팅 주 1번
        finish = {d: 1 for d in days if d % 30 == 29}
        log = {d for d in days if d % 7 in (1, 4)}
        chat = {d for d in days if d % 7 == 3}
        raw, memo = 5, 0.5
    elif kind == "normal":   # 2주에 1권, 기록 주 4번, 채팅 주 3번
        finish = {d: 1 for d in days if d % 14 == 13}
        log = {d for d in days if d % 7 in (0, 2, 4, 5)}
        chat = {d for d in days if d % 7 in (1, 3, 6)}
        raw, memo = 5, 0.5
    elif kind == "heavy":    # 주 2~3권, 기록 매일, 채팅 주 5번, 말투도 잘 맞춤
        finish = {d: 1 for d in days if d % 7 in (2, 6)} | {d: 1 for d in days if d % 14 == 4}
        log = set(days)
        chat = {d for d in days if d % 7 not in (0, 3)}
        raw, memo = 6, 1.0
    elif kind == "binge":    # 첫날 5권 몰아서, 그 뒤엔 아무것도 안 함
        finish = {0: 5}
        log, chat = set(), set()
        raw, memo = 6, 0
    elif kind == "thick":    # 두꺼운 책 한 달에 1권, 기록 매일(메모 자주), 채팅 주 3번
        finish = {d: 1 for d in days if d % 30 == 29}
        log = set(days)
        chat = {d for d in days if d % 7 in (1, 3, 6)}
        raw, memo = 5, 0.7
    return finish, log, chat, raw, memo


def sim_affection(kind, cfg, horizon=400):
    finish, log, chat, raw, memo = reader(kind)
    aff, hist, reach, overflow, memo_acc = 0, [], {}, 0, 0.0
    for d in range(horizon):
        gains, day_refl = [], 0
        for i in range(finish.get(d, 0)):
            r = raw if i == 0 else max(1, math.ceil(raw * cfg["same_day"]))  # 같은 날 두 번째 책부터 절반
            g = min(r, max(0, cfg["daily_refl"] - day_refl))                    # 부원당 하루 독후감 상한
            day_refl += g
            gains.append(g)
        if d in log:                                                            # 읽는 중 기록 (하루 1번)
            memo_acc += memo
            m = 1 if memo_acc >= 1 else 0
            memo_acc -= m
            gains.append(cfg["log"] + m * cfg["memo"])
        if d in chat:                                                           # 하루 첫 채팅
            gains.append(1)
        today = 0
        for g in gains:
            room = max(0, cfg["weekly"] - (sum(hist[-6:]) + today))             # 최근 7일 상한
            gate_max = min([th - 1 for th, gd in cfg["gates"].items() if aff < th and d < gd], default=10**9)
            take = min(g, room, max(0, gate_max - aff))                         # 합류 N일 전엔 단계 바로 아래까지만
            overflow += g - take                                                # 넘친 건 책갈피로
            aff += take
            today += take
        hist.append(today)
        for th in STAGES:
            if aff >= th and th not in reach:
                reach[th] = d + 1
    return reach, aff, overflow


def table(cfg):
    rows = []
    for k in ["light", "normal", "heavy", "binge", "thick"]:
        reach, aff, ov = sim_affection(k, cfg)
        rows.append((k, [reach.get(t, "-") for t in STAGES], ov))
    return rows


def score(cfg):
    t = {k: dict(zip(STAGES, r)) for k, r, _ in table(cfg)}
    def v(k, s):
        x = t[k][s]; return 999 if x == "-" else x
    pen = 0
    n100 = v("normal", 100); pen += max(0, 60 - n100) + max(0, n100 - 90)          # 보통: 두세 달
    h100 = v("heavy", 100); pen += 2 * max(0, 56 - h100)                            # 많이 읽어도 8주 이상
    pen += max(0, v("light", 25) - 45) + max(0, v("light", 45) - 90)                # 가볍게 읽어도 덜 지치게
    th = v("thick", 100); pen += max(0, th - 110)                                   # 두꺼운 책도 기록하면 비슷하게
    pen += max(0, t["binge"][45] != "-" and 1) * 30                                 # 몰아 읽어도 하루에 45는 못 감
    ov = {k: o for k, _, o in table(cfg)}
    pen += ov["normal"] / 20 + ov["light"] / 10                                   # 보통 독자는 상한에 거의 안 걸리게
    pen += abs(h100 - 63) / 10                                                      # 많이 읽는 사람은 9주쯤
    return pen


if __name__ == "__main__":
    best = []
    for weekly, log, memo, g45, g70, g100 in itertools.product(
            [10, 12, 14, 16, 20], [1, 2], [0, 1], [21], [42], [63]):
        cfg = dict(weekly=weekly, log=log, memo=memo, same_day=0.5, daily_refl=10,
                   gates={45: g45, 70: g70, 100: g100})
        best.append((score(cfg), weekly, log, memo, g45, g70, g100, cfg))
    best.sort(key=lambda x: x[:7])
    for b in best[:8]:
        print(b[:7])
    print()
    for name, cfg in [("고른 값", best[0][7]),
                      ("상한·문턱 없음", dict(weekly=999, log=best[0][7]["log"], memo=best[0][7]["memo"], same_day=0.5,
                                          daily_refl=10, gates={}))]:
        print(name, {k: v for k, v in cfg.items()})
        print(f"{'유형':8}" + "".join(f"{s:>6}" for s in STAGES) + "  넘친 점수(400일)")
        for k, r, ov in table(cfg):
            print(f"{k:8}" + "".join(f"{str(x):>6}" for x in r) + f"  {ov}")
        print()


# ---- 장르 점수 (부원 합류) ----
GENRE = dict(per_book=15, same_day=0.5, log=1, log_cap_per_book=10, threshold=30)


def sim_genre(kind, g=GENRE, halving=True, logs=True):
    """한 장르만 읽을 때 그 장르 부원이 합류하는 날. binge 는 첫날 5권을 두 장르(3+2)로 나눠 몇 명 합류하는지."""
    finish, log, _, _, _ = reader(kind)
    if kind == "binge":
        pts = [g["per_book"] if i == 0 or not halving else math.ceil(g["per_book"] * g["same_day"]) for i in range(5)]
        a, b = sum(pts[0:5:2]), sum(pts[1:5:2])  # 번갈아 두 장르
        return sum(x >= g["threshold"] for x in (a, b))
    score, book_log = 0, 0
    for d in range(400):
        if logs and d in log and book_log < g["log_cap_per_book"]:
            score += g["log"]; book_log += 1
        for i in range(finish.get(d, 0)):
            score += g["per_book"] if i == 0 or not halving else math.ceil(g["per_book"] * g["same_day"])
            book_log = 0
        if score >= g["threshold"]:
            return d + 1
    return "-"


if __name__ == "__main__":
    print("장르 점수: 한 장르만 읽을 때 부원 합류일 (binge 는 첫날 두 장르로 5권 → 합류 인원)")
    print(f"{'유형':8}{'지금':>6}{'바꾼 뒤':>8}")
    for k in ["light", "normal", "heavy", "binge", "thick"]:
        print(f"{k:8}{str(sim_genre(k, halving=False, logs=False)):>6}{str(sim_genre(k)):>8}")
