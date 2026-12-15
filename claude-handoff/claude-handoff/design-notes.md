# 독후감 대화·호감도·장르 내 추천 설계 (task ua3763ac5041e9074d2ac4ea6520489e4)

## Done (Dec 15)
- Design Doc: https://claude.ai/artifact/NYgTTEzmCqtjGQRC6zuj7p (doc id ae7c48ce-7e97-4555-9cb7-6cc4a3cc0c03, body node 581db233-ae54)
- Code NOT changed (Jimin asked design first).

## Key decisions in the doc
- Reflection (2~3줄 독후감) once per user_book, received by the book's genre heroine; locked/unmapped -> 서하.
- LLM returns lines + 3 choices (server-chosen tones: liked/neutral/disliked) + reaction + quality(0~2). Never numbers for affection.
- Δ = 1 + clamp(round(T×F×Q), -1, 5); F 1.5 own genre / 1.0 adjacent / 0.7 other / 1.8 her recommendation; Q 0.8~1.2; daily cap 10/heroine.
- Tones: deep, question, playful, personal, challenge. T table per heroine in doc.
- Book brief per ISBN cached (from Aladin description) to ground conversation.
- Recs: weekly batch per heroine from ItemEditorChoice / ItemNewSpecial / keyword ItemSearch(Sort=CustomerRating, outofStockfilter=1) / curated list; exclude category Bestseller top100 + top10% salesPoint; score 0.35 taste + 0.25 quality + 0.2 niche + 0.1 user + 0.1 fresh; sample from top 10.
- Costs (Google pricing page, fetched Dec 15): 2.5 Flash-Lite $0.10/$0.40 per 1M; 3.1 Flash-Lite $0.25/$1.50.

## Unverified
- Aladin daily call limit (official guide page blocked to fetch).
- CategoryIds (blog examples only: SF 50992, 에세이 2551, 자기계발 336).

## Open for Jimin
- skip allowed?, 3 vs 2 choices, negatives, level thresholds, model, curated lists, bestseller cutoff, 3 member names, T table feel.
