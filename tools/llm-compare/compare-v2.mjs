// LLM 비교 테스트 v2 (게임 코드와 무관한 단독 스크립트)
// 실행: node tools/llm-compare/compare-v2.mjs
// 흐름: 카카오 책 검색(target=title) → Hydrogen 으로 책 카드 → 서버 검사로 confidence 보정
//       → Flash-Lite / Hydrogen 답장 → 형식 검사 → 마크다운 리포트 + book-cards-v2.json
// 프롬프트·페르소나·규칙·톤 순서·추가 항목은 v2-prompts.md 에서 그대로 읽어 온다 (코드에 복사하지 않음).
// 키(KAKAO_REST_KEY, LLM_API_KEY)는 backend/.env 에서 읽기만 하고 출력·결과 파일에는 넣지 않는다.
import fs from 'node:fs'
import path from 'node:path'
import { fileURLToPath } from 'node:url'

const here = path.dirname(fileURLToPath(import.meta.url))
const root = path.resolve(here, '..', '..')

const CARD_MODEL = { id: 'gemini-3.5-flash-lite', label: 'Gemini 3.5 Flash-Lite' }
const REPLY_MODELS = [
  { id: 'gemini-3.5-flash-lite', label: 'Gemini 3.5 Flash-Lite' },
  { id: 'gemini-3.1-flash-lite', label: 'Gemini 3.1 Flash-Lite' },
]
const EXPR = ['normal', 'smile', 'surprised', 'shy', 'serious']
const TONES = ['deep', 'question', 'playful', 'personal', 'challenge']
const NICKNAME = '하늘'
const TODAY = new Date()

// ---------- 키 ----------
function readEnv(name) {
  const env = fs.readFileSync(path.join(root, 'backend', '.env'), 'utf8')
  const line = env.split(/\r?\n/).find((l) => l.startsWith(`${name}=`))
  const v = line ? line.slice(name.length + 1).trim() : ''
  if (!v) throw new Error(`backend/.env 에 ${name} 가 없어요.`)
  return v
}
const GEMINI_KEY = readEnv('LLM_API_KEY')
const KAKAO_KEY = readEnv('KAKAO_REST_KEY')
const redact = (s) => String(s ?? '').split(GEMINI_KEY).join('***').split(KAKAO_KEY).join('***')

// ---------- v2-prompts.md 파싱 ----------
const md = fs.readFileSync(path.join(root, 'v2-prompts.md'), 'utf8').replace(/\r\n/g, '\n')

function blockAfter(headingText, lang) {
  const at = md.indexOf(headingText)
  if (at < 0) throw new Error(`v2-prompts.md 에서 '${headingText}' 를 못 찾았어요.`)
  const m = md.slice(at).match(new RegExp('```' + lang + '\\n([\\s\\S]*?)\\n```'))
  if (!m) throw new Error(`'${headingText}' 뒤에 \`\`\`${lang} 블록이 없어요.`)
  return m[1]
}

const CARD_PROMPT = blockAfter('### 1-1. 프롬프트', 'text')
const REPLY_TEMPLATE = blockAfter('### 2-1. 공통 템플릿', 'text')
const EXTRA_ITEMS = JSON.parse(blockAfter('### 추가 항목(선택)', 'json'))

const PERSONAS = {} // firstName -> { name, genre, block, banned: [...] }
for (const part of md.split(/^#### /m).slice(1)) {
  const head = part.split('\n')[0] // 예: 윤서하 (부장, 문학·고전)
  const m = head.match(/^(\S+)\s*\(([^)]*)\)/)
  const block = part.match(/```text\n([\s\S]*?)\n```/)
  if (!m || !block) continue
  const genre = m[2].split(',').pop().trim()
  const bannedLine = block[1].split('\n').find((l) => l.startsWith('금지 표현:')) ?? ''
  const banned = [...bannedLine.matchAll(/"([^"]+)"/g)].map((x) => x[1]).filter((s) => !s.includes('~') && s.length >= 3)
  PERSONAS[m[1].slice(1)] = { name: m[1], genre, block: block[1], banned }
}
if (Object.keys(PERSONAS).length !== 5) throw new Error(`페르소나 5명이 아니라 ${Object.keys(PERSONAS).length}명 읽힘`)

const COMMON_BANNED = ['정말 깊이 와닿네', '흥미로운 시각이야', '멋진 해석이야', '좋은 질문이야', '응원할게', '해 보는 건 어때']

const TONE_ORDER = {}
for (const line of md.split('\n')) {
  const m = line.match(/^\|\s*(\d+)\s*\|\s*\S+\s*\|[^|]*\|\s*([a-z, ]+?)\s*\|$/)
  if (m) TONE_ORDER[Number(m[1])] = m[2].split(',').map((s) => s.trim())
}
const extraTone = md.match(/11번\s+([a-z, ]+?)\s*\/\s*12번\s+([a-z, ]+)/)
TONE_ORDER[11] = extraTone[1].split(',').map((s) => s.trim())
TONE_ORDER[12] = extraTone[2].split(',').map((s) => s.trim())

const items = [...JSON.parse(fs.readFileSync(path.join(root, 'reflections.json'), 'utf8')).items, ...EXTRA_ITEMS]
for (const it of items) if (!TONE_ORDER[it.id] || TONE_ORDER[it.id].length !== 3) throw new Error(`#${it.id} tone 순서를 못 읽음`)

// ---------- 카카오 ----------
async function kakaoLookup(book, author) {
  const url = new URL('https://dapi.kakao.com/v3/search/book')
  url.searchParams.set('query', book)
  url.searchParams.set('target', 'title')
  url.searchParams.set('size', '10')
  try {
    const res = await fetch(url, { headers: { Authorization: `KakaoAK ${KAKAO_KEY}` }, signal: AbortSignal.timeout(15000) })
    if (!res.ok) return { docs: [], pick: null, error: `HTTP ${res.status}` }
    const docs = (await res.json()).documents ?? []
    const norm = (s) => String(s).replace(/\s+/g, '')
    const hit = docs.find((d) => (d.authors ?? []).some((a) => norm(a).includes(norm(author)) || norm(author).includes(norm(a)))) ?? docs[0] ?? null
    return { docs, pick: hit, matchedAuthor: !!hit && (hit.authors ?? []).some((a) => norm(a).includes(norm(author)) || norm(author).includes(norm(a))) }
  } catch (e) {
    return { docs: [], pick: null, error: `요청 실패: ${e.name}` }
  }
}

function kakaoInfo(pick) {
  if (!pick) return { title: '', authors: '', translators: '', publisher: '', datetime: '', contents: '', isbn: '' }
  return {
    title: pick.title ?? '', authors: (pick.authors ?? []).join(', '), translators: (pick.translators ?? []).join(', '),
    publisher: pick.publisher ?? '', datetime: (pick.datetime ?? '').slice(0, 10), contents: pick.contents ?? '',
    isbn: (pick.isbn ?? '').trim().split(/\s+/).find((t) => t.length === 13) ?? (pick.isbn ?? '').trim(),
  }
}

// ---------- Gemini ----------
const S = (extra = {}) => ({ type: 'STRING', ...extra })
const CARD_SCHEMA = {
  type: 'OBJECT',
  properties: {
    identity: {
      type: 'OBJECT',
      properties: { known: { type: 'BOOLEAN' }, author_from_memory: S(), original_title: S(), first_published_year: { type: 'INTEGER' }, one_line_from_memory: S(), match: { type: 'BOOLEAN' } },
      required: ['known', 'author_from_memory', 'original_title', 'first_published_year', 'one_line_from_memory', 'match'],
    },
    confidence: S({ enum: ['high', 'medium', 'low'] }),
    premise: S(),
    themes: { type: 'ARRAY', items: S() },
    characters: { type: 'ARRAY', items: { type: 'OBJECT', properties: { name: S(), role: S(), desc: S() }, required: ['name', 'role', 'desc'] } },
    debate_points: { type: 'ARRAY', items: { type: 'OBJECT', properties: { question: S(), side_a: S(), side_b: S() }, required: ['question', 'side_a', 'side_b'] } },
    known_quotes: { type: 'ARRAY', items: S() },
    spoiler_zones: { type: 'ARRAY', items: { type: 'OBJECT', properties: { label: S(), detail: S() }, required: ['label', 'detail'] } },
    unsure: { type: 'ARRAY', items: S() },
  },
  required: ['identity', 'confidence', 'premise', 'themes', 'characters', 'debate_points', 'known_quotes', 'spoiler_zones', 'unsure'],
}
const lineSchema = { type: 'OBJECT', properties: { expr: S({ enum: EXPR }), text: S() }, required: ['expr', 'text'] }
const REPLY_SCHEMA = {
  type: 'OBJECT',
  properties: {
    lines: { type: 'ARRAY', items: lineSchema, minItems: 2, maxItems: 4 },
    stance: S(),
    choices: { type: 'ARRAY', minItems: 3, maxItems: 3, items: { type: 'OBJECT', properties: { tone: S({ enum: TONES }), text: S(), reaction: lineSchema }, required: ['tone', 'text', 'reaction'] } },
    quality: { type: 'INTEGER' },
  },
  required: ['lines', 'stance', 'choices', 'quality'],
}

async function gemini(model, { system, user, schema, temperature }) {
  const url = `https://generativelanguage.googleapis.com/v1beta/models/${model}:generateContent`
  const body = {
    contents: [{ role: 'user', parts: [{ text: user }] }],
    generationConfig: { maxOutputTokens: 8192, responseMimeType: 'application/json', responseSchema: schema, ...(temperature != null ? { temperature } : {}) },
  }
  if (system) body.systemInstruction = { parts: [{ text: system }] }
  let last
  for (let attempt = 0; attempt < 6; attempt++) {
    const t0 = performance.now()
    let status = 0
    try {
      const res = await fetch(url, { method: 'POST', headers: { 'content-type': 'application/json', 'x-goog-api-key': GEMINI_KEY }, body: JSON.stringify(body), signal: AbortSignal.timeout(300000) })
      status = res.status
      const ms = Math.round(performance.now() - t0)
      const json = await res.json().catch(() => ({}))
      if (res.ok) {
        const cand = json.candidates?.[0]
        const text = (cand?.content?.parts ?? []).filter((p) => !p.thought).map((p) => p.text ?? '').join('')
        return { ok: true, ms, text, finishReason: cand?.finishReason, usage: json.usageMetadata ?? {} }
      }
      last = { ok: false, status, ms, error: `HTTP ${res.status} ${json.error?.status ?? ''} ${json.error?.message ?? ''}`.trim() }
      if (status === 429) break // 한도: 재시도하지 않고 멈춤
      if (status < 500) break
    } catch (e) {
      last = { ok: false, status, ms: Math.round(performance.now() - t0), error: `요청 실패: ${e.name}` }
    }
    if (attempt < 5) { console.log(`  ${model} 재시도 대기 (${last.error.slice(0, 40)})`); await new Promise((r) => setTimeout(r, 15000 * (attempt + 1))) }
  }
  return { ...last, error: redact(last.error) }
}

const fill = (tpl, vars) => Object.entries(vars).reduce((s, [k, v]) => s.split(`{${k}}`).join(v), tpl)

// ---------- 서버 검사: confidence 보정 (낮추기만) ----------
const RANK = { low: 0, medium: 1, high: 2 }
const lower = (a, b) => (RANK[b] < RANK[a] ? b : a)
const normName = (s) => String(s ?? '').replace(/[\s·・\-.]/g, '').toLowerCase()
const hasHangul = (s) => /[가-힣]/.test(s)

function adjustConfidence(card, kakaoDocsCount, info) {
  const reasons = []
  let c = card.confidence
  const id = card.identity ?? {}
  if (kakaoDocsCount === 0 && id.known === false) { c = lower(c, 'low'); reasons.push('① 카카오 결과 없음 + known=false') }
  if (info.authors && id.author_from_memory && hasHangul(id.author_from_memory)) {
    const mem = normName(id.author_from_memory)
    const ok = info.authors.split(',').some((a) => { const n = normName(a); return n && (n.includes(mem) || mem.includes(n)) })
    if (!ok) { c = lower(c, 'low'); reasons.push('② 기억 속 저자와 카카오 저자 불일치') }
  }
  if (id.match === false) { c = lower(c, 'low'); reasons.push('③ match=false') }
  if (info.datetime) {
    const months = (TODAY - new Date(info.datetime)) / (1000 * 60 * 60 * 24 * 30.44)
    const year = new Date(info.datetime).getFullYear()
    if (months <= 12 && Number(id.first_published_year) >= year) { c = lower(c, 'medium'); reasons.push('④ 출간 12개월 이내 → 최대 medium') }
  }
  if (!info.contents.trim() && c !== 'high') { c = lower(c, 'low'); reasons.push('⑤ 소개글 없음') }
  return { adjusted: c, reasons }
}

function cardForReply(card, confidence) {
  const high = confidence === 'high'
  const chars = high && card.characters?.length ? card.characters.map((c) => `${c.name}(${c.role}): ${c.desc}`).join('; ') : '없음'
  const quotes = high && card.known_quotes?.length ? card.known_quotes.join(' / ') : '없음'
  return [
    `confidence: ${confidence}`,
    `설정: ${card.premise}`,
    `주제: ${(card.themes ?? []).join(', ')}`,
    `인물: ${chars}`,
    '토론거리:',
    ...(card.debate_points ?? []).map((d) => `- ${d.question} (A: ${d.side_a} / B: ${d.side_b})`),
    `유명한 문장: ${quotes}`,
    `스포 구간(절대 먼저 말하지 말 것): ${(card.spoiler_zones ?? []).map((z) => z.label).join(', ') || '없음'}`,
    `확실하지 않음: ${(card.unsure ?? []).join(' / ') || '없음'}`,
  ].join('\n')
}

// ---------- 형식 검사 (v2-prompts.md 3번) ----------
function check(parsed, item, persona, confidence) {
  const issues = []
  const lines = (parsed.lines ?? []).map((l) => l.text ?? '')
  if (lines.length < 2 || lines.length > 4) issues.push(`lines ${lines.length}개`)
  lines.forEach((t, i) => { if (t.length > 90) issues.push(`line${i + 1} ${t.length}자(>90)`) })
  const total = lines.join('').length
  if (total > 240) issues.push(`lines 합 ${total}자(>240)`)
  const q = lines.join('').split('?').length - 1
  if (q > 1) issues.push(`물음표 ${q}개`)
  const last = lines[lines.length - 1] ?? ''
  if (!(last.trim().endsWith('?') || ['근데', '반대', '만약에', '반례', '그럼'].some((w) => last.includes(w)))) issues.push('마지막 줄이 반론/질문이 아님')
  const first = lines[0] ?? ''
  for (let i = 0; i + 8 <= first.length; i++) {
    if (item.reflection.includes(first.slice(i, i + 8))) { issues.push(`첫 줄이 독후감 문구 되풀이(“${first.slice(i, i + 8)}”)`); break }
  }
  const all = [...lines, ...(parsed.choices ?? []).map((c) => c.reaction?.text ?? '')].join('\n')
  for (const b of [...COMMON_BANNED, ...persona.banned]) if (all.includes(b)) issues.push(`금지 표현 “${b}”`)
  const yoLines = lines.filter((t) => /요[.!?…~]*$/.test(t.trim())).length
  const bang = lines.join('').split('!').length - 1
  const n = item.heroine
  if (n === '지우' && yoLines * 2 < lines.length) issues.push(`지우: 요 종결 ${yoLines}/${lines.length}`)
  if ((n === '소은' || n === '채린') && bang > 0) issues.push(`${n}: 느낌표 ${bang}개`)
  if (n === '아라' && bang < 1) issues.push('아라: 느낌표 0개')
  if (['서하', '채린', '아라', '소은'].includes(n) && yoLines > 0) issues.push(`${n}: 요 종결 ${yoLines}줄`)
  const tones = TONE_ORDER[item.id]
  if (!Array.isArray(parsed.choices) || parsed.choices.length !== 3) issues.push('선택지 3개 아님')
  else parsed.choices.forEach((c, i) => {
    if (c.tone !== tones[i]) issues.push(`선택지${i + 1} tone ${c.tone}≠${tones[i]}`)
    if ((c.text ?? '').length > 25) issues.push(`선택지${i + 1} ${c.text.length}자(>25)`)
    if ((c.reaction?.text ?? '').length > 70) issues.push(`반응${i + 1} ${c.reaction.text.length}자(>70)`)
    if (!EXPR.includes(c.reaction?.expr)) issues.push(`반응${i + 1} expr(${c.reaction?.expr})`)
  })
  lines.forEach((_, i) => { if (!EXPR.includes(parsed.lines[i].expr)) issues.push(`line${i + 1} expr(${parsed.lines[i].expr})`) })
  if (confidence === 'low' && !['안 읽', '못 읽', '소개글'].some((w) => lines.join('').includes(w))) issues.push('low 인데 “안 읽/못 읽/소개글” 언급 없음')
  return issues
}

const cell = (s) => String(s ?? '').replace(/\|/g, '\\|').replace(/\r?\n/g, '<br>')

function renderReply(r, parsed, issues) {
  if (!r.ok) return `❌ ${cell(r.error)}`
  if (!parsed) return `❌ JSON 파싱 실패 (finish: ${r.finishReason})<br>${cell(r.text.slice(0, 300))}`
  const lines = parsed.lines.map((l) => `[${l.expr}] ${l.text}`).join('<br>')
  const choices = parsed.choices.map((c, i) => `**${i + 1}. (${c.tone})** ${c.text}<br>↳ [${c.reaction?.expr}] ${c.reaction?.text}`).join('<br><br>')
  return `${cell(lines)}<br><br>*stance: ${cell(parsed.stance)}*<br><br>${cell(choices)}<br><br>quality: ${parsed.quality}<br>형식 검사: ${issues.length ? '⚠️ ' + cell(issues.join('; ')) : '✅ 통과'}`
}

const usageText = (r) => (r.ok ? `${(r.ms / 1000).toFixed(1)}초 · 입력 ${r.usage.promptTokenCount ?? '?'} / 출력 ${r.usage.candidatesTokenCount ?? '?'} / 생각 ${r.usage.thoughtsTokenCount ?? 0} / 합계 ${r.usage.totalTokenCount ?? '?'}` : '실패')

// ---------- 실행 ----------
const stat = () => ({ ok: 0, fail: 0, ms: 0, prompt: 0, out: 0, thoughts: 0, total: 0, issues: 0 })
const add = (s, r) => {
  if (r.ok) { s.ok++; s.ms += r.ms; s.prompt += r.usage.promptTokenCount ?? 0; s.out += r.usage.candidatesTokenCount ?? 0; s.thoughts += r.usage.thoughtsTokenCount ?? 0; s.total += r.usage.totalTokenCount ?? 0 } else s.fail++
}
const cardStats = stat()
const replyStats = Object.fromEntries(REPLY_MODELS.map((m) => [m.id, stat()]))
const cardCache = new Map() // isbn(또는 제목) -> { card, raw, info, ... }
const cardsJson = []
const sections = []
const blind = []
let halted = false

for (const it of items) {
  const persona = PERSONAS[it.heroine]
  if (!persona) { console.log(`#${it.id} 페르소나 '${it.heroine}' 없음, 건너뜀`); continue }

  // 1) 카카오
  const k = await kakaoLookup(it.book, it.author)
  const info = kakaoInfo(k.pick)
  console.log(`#${it.id} 카카오: ${k.error ?? `${k.docs.length}건`}${k.pick ? ' → 선택됨' : ''}`)

  // 2) 책 카드 (같은 책이면 재사용)
  const cacheKey = info.isbn || `${it.book}|${it.author}`
  let entry = cardCache.get(cacheKey)
  let reused = !!entry
  if (!entry) {
    const prompt = fill(CARD_PROMPT, { title: info.title || it.book, authors: info.authors || it.author, translators: info.translators || '없음', publisher: info.publisher || '없음', datetime: info.datetime || '없음', contents: info.contents })
    const r = await gemini(CARD_MODEL.id, { user: prompt, schema: CARD_SCHEMA, temperature: 0.3 })
    add(cardStats, r)
    if (r.status === 429) halted = true
    let card = null
    try { card = JSON.parse(r.text) } catch { /* 아래에서 실패 처리 */ }
    entry = { r, card, info, kakaoCount: k.docs.length, forBook: it.book }
    if (card) {
      const { adjusted, reasons } = adjustConfidence(card, k.docs.length, info)
      entry.adjusted = adjusted
      entry.reasons = reasons
      cardsJson.push({ item_ids: [it.id], book: it.book, author: it.author, kakao: info, kakao_result_count: k.docs.length, confidence_model: card.confidence, confidence_adjusted: adjusted, adjust_reasons: reasons, card })
    }
    cardCache.set(cacheKey, entry)
    console.log(`#${it.id} 책 카드: ${r.ok && card ? `${card.confidence} → ${entry.adjusted}` : 'FAIL'} ${r.ms}ms`)
  } else {
    cardsJson.find((c) => c.book === entry.forBook)?.item_ids.push(it.id)
    console.log(`#${it.id} 책 카드: 재사용`)
  }

  const confidence = entry.adjusted ?? 'low'
  const cardText = entry.card ? cardForReply(entry.card, confidence) : 'confidence: low\n설정: 정보 없음\n확실하지 않음: 책 카드 생성 실패'

  // 3) 답장
  const tones = TONE_ORDER[it.id]
  const prompt = fill(REPLY_TEMPLATE, {
    name: persona.name, genre: persona.genre, persona_block: fill(persona.block, { nickname: NICKNAME }), nickname: NICKNAME,
    book: it.book, author: it.author, card_for_reply: cardText, reflection: it.reflection, tones: tones.join(', '),
  })
  const outs = []
  for (const m of REPLY_MODELS) {
    const r = halted ? { ok: false, ms: 0, error: '429 한도로 중단 — 호출 안 함' } : await gemini(m.id, { user: prompt, schema: REPLY_SCHEMA, temperature: 0.8 })
    if (r.status === 429) halted = true
    let parsed = null
    try { parsed = JSON.parse(r.text) } catch { /* 표에 실패로 표시 */ }
    const issues = r.ok && parsed ? check(parsed, it, persona, confidence) : ['응답 없음']
    add(replyStats[m.id], r)
    if (issues.length) replyStats[m.id].issues++
    outs.push({ r, parsed, issues })
    console.log(`#${it.id} ${persona.name} ${m.id}: ${r.ok ? 'OK' : 'FAIL'} ${r.ms}ms 형식문제 ${issues.length}`)
  }
  blind.push({ id: it.id, first: outs[0].parsed?.lines?.[0]?.text ?? '(없음)', who: persona.name })

  const card = entry.card
  const cardBlock = card
    ? [
        `- **confidence:** ${card.confidence} → **${confidence}**${entry.reasons.length ? ` (보정: ${entry.reasons.join(', ')})` : ' (보정 없음)'}${reused ? ' · 같은 책 카드 재사용' : ''}`,
        `- **기억 속 저자:** ${card.identity?.author_from_memory || '(없음)'} · known=${card.identity?.known} · match=${card.identity?.match} · 초판 ${card.identity?.first_published_year || '?'}`,
        `- **premise:** ${card.premise}`,
        `- **토론거리:** ${(card.debate_points ?? []).map((d) => d.question).join(' / ') || '(없음)'}`,
        `- **스포 구간 라벨:** ${(card.spoiler_zones ?? []).map((z) => z.label).join(', ') || '(없음)'}`,
        `- **unsure:** ${(card.unsure ?? []).join(' / ') || '(없음)'}`,
      ].join('\n')
    : `- ❌ 책 카드 생성 실패: ${entry.r.ok ? 'JSON 파싱 실패' : entry.r.error}`

  sections.push([
    `### ${it.id}. ${persona.name} · 『${it.book}』 (${it.author})`,
    '',
    `> ${it.reflection}`,
    '',
    `- **check:** ${it.check}`,
    `- **expected_tone:** ${it.expected_tone} · 선택지 tone 순서: ${tones.join(' → ')}`,
    '',
    '**카카오 매칭**',
    '',
    info.title
      ? `- ${info.title} / ${info.authors}${info.translators ? ` (역 ${info.translators})` : ''} / ${info.publisher} / ${info.datetime} / ISBN ${info.isbn}${k.matchedAuthor ? '' : ' / ⚠️ 저자 불일치(첫 문서 사용)'}\n- 소개글: ${info.contents.slice(0, 60)}${info.contents.length > 60 ? '…' : ''}`
      : `- 결과 없음 (${k.error ?? '검색 0건'})`,
    '',
    '**책 카드 요약**',
    '',
    cardBlock,
    '',
    `| | ${REPLY_MODELS[0].label} | ${REPLY_MODELS[1].label} |`,
    '|---|---|---|',
    `| 답장 + 선택지 | ${renderReply(outs[0].r, outs[0].parsed, outs[0].issues)} | ${renderReply(outs[1].r, outs[1].parsed, outs[1].issues)} |`,
    `| 시간·토큰 | ${usageText(outs[0].r)} | ${usageText(outs[1].r)} |`,
    '',
  ].join('\n'))
  if (halted) { console.log('429 → 여기서 중단하고 지금까지 결과 저장'); break }
}

// ---------- 리포트 ----------
const now = new Date()
const p2 = (n) => String(n).padStart(2, '0')
const stamp = `${now.getFullYear()}${p2(now.getMonth() + 1)}${p2(now.getDate())}-${p2(now.getHours())}${p2(now.getMinutes())}`
const avg = (s) => (s.ok ? (s.ms / s.ok / 1000).toFixed(1) + '초' : '-')
const row = (label, s) => `| ${label} | ${s.ok}/${s.ok + s.fail} | ${avg(s)} | ${s.prompt} | ${s.out} | ${s.thoughts} | ${s.total} | ${s.issues ?? '-'} |`
const report = [
  '# LLM 비교 테스트 v2 — 책 카드 + 입장 갖기 + 말투 시트',
  '',
  `실행: ${now.toLocaleString('ko-KR')} · 입력: reflections.json 10개 + 추가 항목 2개(11 가짜 책, 12 코스모스 재사용) · 프롬프트·페르소나·규칙은 \`v2-prompts.md\` 그대로`,
  '',
  ...(halted ? ['> ⚠️ **429(한도)로 중간에 중단됨** — 성공한 호출까지만 저장했어요. 이후 항목은 없습니다.', ''] : []),
  '## 요약',
  '',
  '| 단계 / 모델 | 성공 | 평균 응답 시간 | 입력 토큰 합 | 출력 토큰 합 | 생각 토큰 합 | 전체 토큰 합 | 형식 검사 문제 건수 |',
  '|---|---|---|---|---|---|---|---|',
  row(`책 카드 생성 — ${CARD_MODEL.label} (책 ${cardCache.size}권)`, { ...cardStats, issues: undefined }),
  ...REPLY_MODELS.map((m) => row(`답장 — ${m.label}`, replyStats[m.id])),
  '',
  '형식 검사는 v2-prompts.md 3번 기준(lines 2~4개·길이, 물음표 1개 이하, 마지막 줄 반론/질문, 독후감 되풀이, 금지 표현, 부원별 말투 표지, 선택지, low 시 솔직 언급, expr). 말투·사실 정확성은 항목별 check 를 보고 사람이 판단.',
  '',
  '## 항목별 결과',
  '',
  ...sections,
  '## 블라인드 말투 확인',
  '',
  '아래는 Flash-Lite 답장의 첫 줄만 이름 없이 나열한 것입니다. 누구 말투인지 먼저 맞혀 보세요. 정답은 표 아래에 있습니다.',
  '',
  '| # | 첫 줄 (Flash-Lite) |',
  '|---|---|',
  ...blind.map((b) => `| ${b.id} | ${cell(b.first)} |`),
  '',
  '<details><summary>정답 보기</summary>',
  '',
  blind.map((b) => `${b.id}번: ${b.who}`).join(' · '),
  '',
  '</details>',
  '',
].join('\n')

const outDir = path.join(here, 'results')
fs.mkdirSync(outDir, { recursive: true })
const outFile = path.join(outDir, `llm-compare-v2-${stamp}.md`)
const cardFile = path.join(outDir, 'book-cards-v2.json')
fs.writeFileSync(outFile, redact(report), 'utf8')
fs.writeFileSync(cardFile, redact(JSON.stringify(cardsJson, null, 2)), 'utf8')
console.log('결과 파일:', outFile)
console.log('책 카드 JSON:', cardFile)
