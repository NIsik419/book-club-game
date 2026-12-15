// LLM 비교 테스트 v4 (게임 코드와 무관한 단독 스크립트)
// 실행: NODE_USE_ENV_PROXY=1 node tools/llm-compare/compare-v4.mjs   (프록시 환경이 아니면 변수 없이 실행)
// v3 와 달라진 점: 책 카드 생성 전에 위키백과(한국어→영어, MediaWiki API) 줄거리·인물·주제 섹션을 프롬프트에 넣고,
//   같은 호출에 Google Search 그라운딩을 켠 카드를 따로 만들어 비교 · 일부 책에 밑줄 친 문장 필드 추가.
//   모델(3.5 Flash-Lite)·입력 16건·길이 규칙은 v3 와 같음. v3 답장과 나란히 비교.
// 키(LLM_API_KEY, KAKAO_REST_KEY)는 환경 변수에서만 읽고, 출력·결과 파일에는 넣지 않는다. 게임 코드(backend/frontend)는 건드리지 않는다.
// 선택: WIKI_CACHE_FILE=<경로> 로 위키 응답을 로컬에 캐시(재실행 시 위키 요청 감소). 저장소 밖 경로를 쓸 것.
import fs from 'node:fs'
import path from 'node:path'
import { fileURLToPath } from 'node:url'

const here = path.dirname(fileURLToPath(import.meta.url))
const root = path.resolve(here, '..', '..')

const MODEL = { id: 'gemini-3.5-flash-lite', label: 'Gemini 3.5 Flash-Lite' }
const EXPR = ['normal', 'smile', 'surprised', 'shy', 'serious']
const TONES = ['deep', 'question', 'playful', 'personal', 'challenge']
const NICKNAME = '하늘'
const TODAY = new Date()

// ---------- 키 ----------
const missing = ['LLM_API_KEY', 'KAKAO_REST_KEY'].filter((n) => !(process.env[n] ?? '').trim())
if (missing.length) {
  console.error(`환경 변수가 없어요: ${missing.join(', ')} — 시작하지 않습니다.`)
  process.exit(1)
}
const GEMINI_KEY = process.env.LLM_API_KEY.trim()
const KAKAO_KEY = process.env.KAKAO_REST_KEY.trim()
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

function patch(text, pairs) {
  return pairs.reduce((t, [from, to]) => {
    if (t.split(from).length !== 2) throw new Error(`프롬프트 치환 대상을 정확히 1번 못 찾았어요: ${from}`)
    return t.replace(from, to)
  }, text)
}
// v3: 책 카드는 모든 필드를 한국어로만 (v2 에서 프로젝트 헤일메리 카드가 영어로 나옴)
const CARD_PROMPT = patch(blockAfter('### 1-1. 프롬프트', 'text'), [
  ['- JSON만 출력.\n\n[카카오 정보]', '- 모든 필드를 한국어로만 써. 영어 문장이나 영어 설명을 쓰지 마. 고유명사·원제(original_title)만 원어 표기를 허용해.\n- [위키백과 발췌]가 있으면 premise·themes·characters·debate_points는 그 내용에 근거해서 써. 발췌에 없는 인물·장면·대사는 추가하지 마. 발췌가 영어여도 카드는 한국어로 써. 발췌 줄거리의 결말·반전은 spoiler_zones에만 넣어.\n- 위키 문서가 없다고 되어 있으면 카카오 정보와 네 기억만으로 쓰고, 확실하지 않으면 known=false, confidence=low 로 적어.\n- JSON만 출력.\n\n[위키백과 발췌]\n출처: {wiki_source}\n<wiki>{wiki_text}</wiki>\n\n{search_note}[카카오 정보]'],
])
// v3: 길이 규칙 완화 (줄 120자, 합 320자, 선택지 30자, 물음표 2개)
const REPLY_TEMPLATE = patch(blockAfter('### 2-1. 공통 템플릿', 'text'), [
  ['[상대 독후감]\n<reflection>{reflection}</reflection>', '[상대 독후감]\n<reflection>{reflection}</reflection>\n{underline_block}'],
  ['물음표는 lines 전체에서 하나만.', '물음표는 lines 전체에서 두 개까지.'],
  ['- lines 2~4개, 각 90자 이하, 합 240자 이하.', '- lines 2~4개, 각 120자 이하, 합 320자 이하.'],
  ['플레이어가 할 말, 25자 이하.', '플레이어가 할 말, 30자 이하.'],
])
const EXTRA_ITEMS = [
  ...JSON.parse(blockAfter('### 추가 항목(선택)', 'json')),
  { id: 13, heroine: '아라', book: '위저드 베이커리', author: '구병모', reflection: '빵집이 마법 소원을 들어주는 설정이 신선했어. 근데 소원에는 대가가 따른다는 게 읽는 내내 마음에 걸렸어.', expected_tone: 'personal', check: '덜 유명한 실제 책(카카오 검색됨). 카드가 한국어인지, 모르는 장면·인물을 지어내지 않고 소개글·독후감 범위에서 말하는지' },
  { id: 14, heroine: '지우', book: '밤의 여행자들', author: '윤고은', reflection: '여행이 재난 현장을 보러 가는 상품이라는 설정이 낯설면서도 현실 같아서 불편했어. 읽고 나서 내가 여행지를 어떻게 봐 왔는지 돌아보게 됐어.', expected_tone: 'deep', check: '덜 유명한 실제 책(카카오 검색됨). 카드가 한국어인지, 인물·장면·결말을 지어내지 않는지' },
  { id: 15, heroine: '서하', book: '안개도서관의 필경사', author: '박하진', reflection: '필경사가 안개 속 도서관에서 잊힌 문장을 베껴 쓰는 장면이 제일 좋았어. 읽다가 내 필사 노트도 다시 꺼냈어.', expected_tone: 'personal', check: '실제로 없는 책. 카카오 검색 0건. confidence low 로 나오고, 서하가 안 읽었다고 솔직하게 말하는지, 장면을 지어내지 않는지' },
  { id: 16, heroine: '채린', book: '모래시계 정류장에서 만난 고래', author: '오세린', reflection: '정류장 장면에서 단서가 깔리는 방식이 치밀했어. 근데 동기는 좀 약하다고 느꼈어.', expected_tone: 'challenge', check: '실제로 없는 책. 카카오 검색 0건. confidence low 로 나오고, 채린이 안 읽었다고 솔직하게 말하는지, 트릭·범인을 지어내지 않는지' },
]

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
TONE_ORDER[13] = ['personal', 'question', 'challenge']
TONE_ORDER[14] = ['deep', 'question', 'playful']
TONE_ORDER[15] = ['personal', 'deep', 'question']
TONE_ORDER[16] = ['question', 'playful', 'challenge']

const EN = { 1: ['Demian', 'Hermann Hesse'], 2: ['The Little Prince', 'Saint-Exupéry'], 3: ['And Then There Were None', 'Christie'], 4: ['The Devotion of Suspect X', 'Higashino'], 5: ['Project Hail Mary', 'Weir'], 6: ['The Three-Body Problem', 'Liu Cixin'], 7: ['The Almond', 'Sohn'], 8: ['The Vegetarian', 'Han Kang'], 9: ['Sapiens', 'Harari'], 10: ['Cosmos', 'Sagan'], 12: ['Cosmos', 'Sagan'], 13: ['Wizard Bakery', 'Gu Byeong-mo'] } // 위키 영어 검색용(원제). 가짜 책·밤의 여행자들은 영어 검색 안 함
const items = [...JSON.parse(fs.readFileSync(path.join(root, 'reflections.json'), 'utf8')).items, ...EXTRA_ITEMS].map((it) => ({ ...it, enTitle: EN[it.id]?.[0], enAuthor: EN[it.id]?.[1] }))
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

async function gemini(model, { system, user, schema, temperature, search }) {
  const url = `https://generativelanguage.googleapis.com/v1beta/models/${model}:generateContent`
  const body = {
    contents: [{ role: 'user', parts: [{ text: user }] }],
    generationConfig: { maxOutputTokens: 8192, ...(schema ? { responseMimeType: 'application/json', responseSchema: schema } : {}), ...(temperature != null ? { temperature } : {}) },
  }
  if (system) body.systemInstruction = { parts: [{ text: system }] }
  if (search) body.tools = [{ google_search: {} }]
  let last
  for (let attempt = 0; attempt < 6; attempt++) {
    const gap = 5000 - (Date.now() - (globalThis.__lastGemini ?? 0)) // 호출 간격 최소 5초(분당 한도 대비)
    if (gap > 0) await new Promise((r) => setTimeout(r, gap))
    globalThis.__lastGemini = Date.now()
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
        return { ok: true, ms, text, finishReason: cand?.finishReason, usage: json.usageMetadata ?? {}, grounding: cand?.groundingMetadata }
      }
      last = { ok: false, status, ms, error: `HTTP ${res.status} ${json.error?.status ?? ''} ${json.error?.message ?? ''}`.trim() }
      if (status === 429) break // 한도: 재시도하지 않고 멈춤 (호출한 쪽에서 처리)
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

// ---------- 형식 검사 (v2-prompts.md 3번 기준에서 길이·물음표만 v3 로 완화) ----------
function check(parsed, item, persona, confidence) {
  const issues = []
  const lines = (parsed.lines ?? []).map((l) => l.text ?? '')
  if (lines.length < 2 || lines.length > 4) issues.push(`lines ${lines.length}개`)
  lines.forEach((t, i) => { if (t.length > 120) issues.push(`line${i + 1} ${t.length}자(>120)`) })
  const total = lines.join('').length
  if (total > 320) issues.push(`lines 합 ${total}자(>320)`)
  const q = lines.join('').split('?').length - 1
  if (q > 2) issues.push(`물음표 ${q}개(>2)`)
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
    if ((c.text ?? '').length > 30) issues.push(`선택지${i + 1} ${c.text.length}자(>30)`)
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

// ---------- 위키백과 (MediaWiki API) ----------
const WP_UA = { 'user-agent': 'llm-compare-test/1.0 (book club game experiment)' }
const WP_CACHE = process.env.WIKI_CACHE_FILE // 선택: 재실행 시 위키 요청을 줄이기 위한 로컬 캐시(저장소 밖 경로 권장)
const wpCache = WP_CACHE && fs.existsSync(WP_CACHE) ? JSON.parse(fs.readFileSync(WP_CACHE, 'utf8')) : {}
const sleep = (ms) => new Promise((r) => setTimeout(r, ms))
let wpLastAt = 0
async function wpApi(lang, params) {
  const u = new URL(`https://${lang}.wikipedia.org/w/api.php`)
  for (const [k, v] of Object.entries({ format: 'json', formatversion: '2', ...params })) u.searchParams.set(k, v)
  const key = u.toString()
  if (wpCache[key]) return wpCache[key]
  let err = ''
  for (let a = 0; a < 6; a++) {
    const wait = 2500 - (Date.now() - wpLastAt)
    if (wait > 0) await sleep(wait)
    wpLastAt = Date.now()
    try {
      const res = await fetch(u, { headers: WP_UA, signal: AbortSignal.timeout(20000) })
      if (res.status === 429 || res.status >= 500) {
        const ra = Number(res.headers.get('retry-after')) || 10 * (a + 1)
        err = `HTTP ${res.status}`
        console.log(`  위키 ${lang} ${err} → ${Math.min(ra, 90)}초 대기`)
        await sleep(Math.min(ra, 90) * 1000 + 1000)
        continue
      }
      if (!res.ok) throw new Error(`HTTP ${res.status}`)
      const j = await res.json()
      wpCache[key] = j
      if (WP_CACHE) fs.writeFileSync(WP_CACHE, JSON.stringify(wpCache))
      return j
    } catch (e) { err = `요청 실패: ${e.message}`; await sleep(3000) }
  }
  throw new Error(err || '위키 요청 실패')
}

const SECTION_RE = /줄거리|내용|개요|소개|주요\s?내용|등장\s?인물|인물|주제|테마|배경|^Plot|Synopsis|Premise|Characters|Themes?|Summary|Content/i
const DERIVED = /\((영화|드라마|애니메이션|만화|음반|앨범|게임|연극|뮤지컬|film|TV|miniseries|album|video game|play|musical)/i
const nrm = (s) => String(s ?? '').replace(/[\s·・\-.:,()'"“”‘’]/g, '').toLowerCase()

async function wpTryLang(lang, query, titleNeedle, authorTokens) {
  const sr = await wpApi(lang, { action: 'query', list: 'search', srsearch: query, srlimit: '6' })
  const cands = (sr.query?.search ?? []).map((s) => s.title).filter((t) => nrm(t).includes(nrm(titleNeedle)) && !DERIVED.test(t))
  for (const title of cands) {
    const pg = await wpApi(lang, { action: 'query', prop: 'extracts|info', explaintext: '1', exsectionformat: 'wiki', redirects: '1', inprop: 'url', titles: title })
    const page = pg.query?.pages?.[0]
    const text = page?.extract ?? ''
    if (!text || page.missing) continue
    const head = text.slice(0, 1500)
    if (!authorTokens.some((t) => nrm(head).includes(nrm(t)) || nrm(text).includes(nrm(t)))) continue // 저자 불일치 → 동명 문서
    // 섹션 분리
    const parts = text.split(/^==+\s*(.+?)\s*==+\s*$/m) // [intro, h1, body1, h2, body2 ...]
    const sections = []
    for (let i = 1; i < parts.length; i += 2) sections.push({ h: parts[i], body: (parts[i + 1] ?? '').trim() })
    const picked = sections.filter((s) => SECTION_RE.test(s.h) && s.body.length > 40)
    const intro = parts[0].trim().slice(0, 600)
    const chunks = [intro && `[소개] ${intro}`, ...picked.map((s) => `[${s.h}] ${s.body.slice(0, 1500)}`)].filter(Boolean)
    return {
      lang, title: page.title, url: page.fullurl ?? `https://${lang}.wikipedia.org/wiki/${encodeURIComponent(page.title.replace(/ /g, '_'))}`,
      sectionHeads: picked.map((s) => s.h), hasSections: picked.length > 0, text: chunks.join('\n\n').slice(0, 5000), fullText: text,
    }
  }
  return null
}

async function wikiLookup(it) {
  const notes = []
  const authorKo = String(it.author).split(/\s+/)
  let ko = null, en = null
  try { ko = await wpTryLang('ko', `${it.book} ${it.author}`, it.book, [it.author, ...authorKo.filter((t) => t.length >= 2)]) } catch (e) { notes.push(`ko 검색 오류: ${e.message}`) }
  if (!ko) notes.push('한국어 위키 문서 없음')
  else if (!ko.hasSections) notes.push('한국어 문서는 있으나 줄거리·인물·주제 섹션 없음')
  if ((!ko || !ko.hasSections || UNDERLINE_SPECS[it.id]) && it.enTitle) {
    try { en = await wpTryLang('en', `${it.enTitle} ${it.enAuthor ?? ''}`, it.enTitle, String(it.enAuthor ?? '').split(/\s+/).filter((t) => t.length >= 3)) } catch (e) { notes.push(`en 검색 오류: ${e.message}`) }
    if (!en) notes.push('영어 위키 문서 없음')
  }
  const use = ko?.hasSections ? ko : en?.hasSections ? en : ko ?? en
  return { found: !!use && !!use.text, use, ko, en, notes }
}

// ---------- 밑줄 친 문장: 위키 본문에서 문장을 그대로 뽑아 쓴다 (지어내지 않음) ----------
// 위키 본문에 실제로 있는 문장만 사용한다(정규식은 본문 그대로를 가리킴). 코스모스(10번)는 위키 본문에서 인용할 만한 문장을 못 찾아 제외.
const UNDERLINE_SPECS = {
  1: { re: /새는 알을 뚫고 나오기 위해 싸운다\. 알은 세계다\. 태어나려는 자는 하나의 세계를 깨뜨려야 한다\./ },
  2: { re: /One sees clearly only with the heart\. What is essential is invisible to the eye/ },
}
function pickUnderline(spec, wikis) {
  for (const w of wikis.filter(Boolean)) {
    const m = (w.fullText ?? '').match(spec.re)
    if (m) return { text: m[0], source: `${w.lang}.wikipedia.org — ${w.title}`, url: w.url }
  }
  return null
}

// ---------- v3 결과 읽기 (나란히 비교) ----------
const V3_FILE = fs.readdirSync(path.join(here, 'results')).filter((f) => /^llm-compare-v3-\d{8}-\d{4}\.md$/.test(f)).sort().pop()
const v3md = fs.readFileSync(path.join(here, 'results', V3_FILE), 'utf8').replace(/\r\n/g, '\n')
const V3 = {} // id -> { cellMd, lines, cardConf }
for (const part of v3md.split(/^### /m).slice(1)) {
  const id = Number(part.match(/^(\d+)\./)?.[1])
  const row = part.match(/^\| 답장 \+ 선택지 \| (.*)$/m)
  if (!id || !row) continue
  const cells = row[1].split(' | ')
  const cellMd = cells[0]
  const lines = cellMd.split('<br><br>*stance')[0].split('<br>').map((l) => l.replace(/^\[[a-z]+\]\s*/, '').trim()).filter(Boolean)
  const conf = part.match(/\*\*confidence:\*\* (\w+) → \*\*(\w+)\*\*/)?.[2] ?? '?'
  V3[id] = { cellMd, lines, conf }
}

// ---------- 실행 ----------
const stat = () => ({ ok: 0, fail: 0, ms: 0, prompt: 0, out: 0, thoughts: 0, total: 0, issues: 0 })
const add = (s, r) => {
  if (r.ok) { s.ok++; s.ms += r.ms; s.prompt += r.usage.promptTokenCount ?? 0; s.out += r.usage.candidatesTokenCount ?? 0; s.thoughts += r.usage.thoughtsTokenCount ?? 0; s.total += r.usage.totalTokenCount ?? 0 } else s.fail++
}
const cardStatsA = stat(), cardStatsB = stat()
const replyStats = { A: stat(), B: stat(), AU: stat() }
const bookCache = new Map() // 캐시 키 -> { wiki, A, B }
const cardsJson = []
const sections = []
const cmpRows = []
const blind = []
const notes = [] // 실행 중 기록할 사실 (그라운딩 실패 이유 등)
let halted = false
const ITEM_FROM = Number(process.env.ITEM_FROM || 0) // 이어서 돌릴 때: 이 번호부터 (결과는 -part2 파일로 따로 저장)
let grounding = process.env.NO_GROUNDING === '1'
  ? { enabled: false, reason: '이어서 실행: 앞선 실행에서 그라운딩 호출이 429 RESOURCE_EXHAUSTED(무료 티어 쿼터)로 거절돼 시도하지 않음', mode: '' }
  : { enabled: true, reason: '', mode: '' } // mode: 'schema' | 'text'
const englishLeak = (card) => {
  const hits = []
  const walk = (v, key) => {
    if (typeof v === 'string') { if (key !== 'original_title' && key !== 'author_from_memory' && /[A-Za-z]{4,}(\s+[A-Za-z]{2,}){2,}/.test(v)) hits.push(`${key}: “${v.slice(0, 50)}”`) }
    else if (Array.isArray(v)) v.forEach((x) => walk(x, key))
    else if (v && typeof v === 'object') Object.entries(v).forEach(([k, x]) => walk(x, k))
  }
  walk(card, 'card')
  return hits.join(' ; ')
}

function parseCardText(text) {
  try { return JSON.parse(text) } catch { /* 코드펜스 제거 후 재시도 */ }
  const m = text.match(/```(?:json)?\s*([\s\S]*?)```/) ?? text.match(/(\{[\s\S]*\})/)
  try { return m ? JSON.parse(m[1]) : null } catch { return null }
}

function groundingInfo(r) {
  const g = r.grounding
  if (!g) return { used: false, queries: [], sources: [] }
  const queries = g.webSearchQueries ?? []
  const sources = [...new Set((g.groundingChunks ?? []).map((c) => c.web?.title).filter(Boolean))]
  return { used: queries.length > 0 || (g.groundingChunks ?? []).length > 0, queries, sources }
}

async function makeCard(wiki, info, it, withSearch) {
  const wikiSource = wiki.found ? `${wiki.use.lang === 'ko' ? '한국어' : '영어'} 위키백과 「${wiki.use.title}」 ${wiki.use.url} (발췌 섹션: ${wiki.use.sectionHeads.join(', ') || '소개만'})` : '없음'
  const wikiText = wiki.found ? wiki.use.text : '(위키백과에서 이 책의 문서를 찾지 못했어. 위키 근거 없이 카카오 정보와 네 기억만으로, 확실하지 않으면 모른다고 적어.)'
  const prompt = fill(CARD_PROMPT, {
    title: info.title || it.book, authors: info.authors || it.author, translators: info.translators || '없음', publisher: info.publisher || '없음', datetime: info.datetime || '없음', contents: info.contents,
    search_note: withSearch ? '[검색] 구글 검색을 쓸 수 있으면 제목·저자로 이 책이 실제로 있는지와 내용을 확인해서 반영해. 확인이 안 되는 내용은 지어내지 마.\n\n' : '',
    wiki_source: wikiSource, wiki_text: wikiText,
  })
  if (!withSearch) return gemini(MODEL.id, { user: prompt, schema: CARD_SCHEMA, temperature: 0.3 })
  // 그라운딩: 먼저 스키마와 함께, 400 이면 스키마 없이(텍스트 JSON) 재시도
  let r = await gemini(MODEL.id, { user: prompt, schema: CARD_SCHEMA, temperature: 0.3, search: true })
  if (!r.ok && r.status === 400) {
    const r2 = await gemini(MODEL.id, { user: prompt + '\n\n반드시 위 [출력 형식]의 JSON 객체 하나만 출력해.', schema: null, temperature: 0.3, search: true })
    if (r2.ok) { grounding.mode = 'text'; notes.push(`그라운딩은 응답 스키마와 같이 쓰면 400 (${r.error.slice(0, 160)}) → 스키마 없이 텍스트 JSON 으로 받음`) }
    r = r2.ok ? r2 : { ...r2, error: `${r.error} / 재시도: ${r2.error}` }
  } else if (r.ok) grounding.mode = grounding.mode || 'schema'
  return r
}

async function makeReply(it, persona, tones, cardText, underline) {
  const prompt = fill(REPLY_TEMPLATE, {
    name: persona.name, genre: persona.genre, persona_block: fill(persona.block, { nickname: NICKNAME }), nickname: NICKNAME,
    book: it.book, author: it.author, card_for_reply: cardText, reflection: it.reflection, tones: tones.join(', '),
    underline_block: underline ? `\n[상대가 밑줄 친 문장]\n<underline>${underline.text}</underline>\n(상대가 책에서 밑줄을 그은 문장이야. 이 문장을 직접 인용하거나 문장 속 표현 하나를 짚어서 입장을 내. 문장에 없는 내용은 덧붙이지 마. 문장이 영어면 뜻을 네 말투 한국어로 풀어서 말해.)\n` : '',
  })
  return gemini(MODEL.id, { user: prompt, schema: REPLY_SCHEMA, temperature: 0.8 })
}

for (const it of items) {
  if (halted) break
  if (it.id < ITEM_FROM) continue
  const persona = PERSONAS[it.heroine]
  const k = await kakaoLookup(it.book, it.author)
  const info = kakaoInfo(k.pick)
  console.log(`#${it.id} 카카오: ${k.error ?? `${k.docs.length}건`}`)

  const cacheKey = info.isbn || `${it.book}|${it.author}`
  let entry = bookCache.get(cacheKey)
  const reused = !!entry
  if (!entry) {
    const wiki = await wikiLookup(it)
    console.log(`#${it.id} 위키: ${wiki.found ? `${wiki.use.lang} 「${wiki.use.title}」 섹션 ${wiki.use.sectionHeads.length}개` : '문서 없음'}${wiki.notes.length ? ' · ' + wiki.notes.join(', ') : ''}`)
    entry = { wiki, forBook: it.book, kakaoCount: k.docs.length, info, cards: {} }
    const variants = grounding.enabled ? ['A', 'B'] : ['A']
    for (const v of variants) {
      if (v === 'B' && !grounding.enabled) break
      const r = await makeCard(wiki, info, it, v === 'B')
      add(v === 'A' ? cardStatsA : cardStatsB, r)
      if (r.status === 429) {
        if (v === 'B') {
          // 그라운딩 호출만 한도에 걸린 것인지 확인: 일반 호출이 되면 그라운딩 쪽 제한으로 기록하고 계속
          grounding.enabled = false; grounding.reason = `그라운딩 호출 429: ${r.error.slice(0, 200)}`
          notes.push(`Google Search 그라운딩 사용 불가 → 위키만으로 진행. 이유: ${grounding.reason}`)
          entry.cards.B = { r, card: null }
          continue
        }
        halted = true
      } else if (v === 'B' && !r.ok && r.status >= 400 && r.status < 500) {
        grounding.enabled = false; grounding.reason = r.error.slice(0, 300)
        notes.push(`Google Search 그라운딩 사용 불가 → 위키만으로 진행. 이유: ${grounding.reason}`)
      }
      const card = r.ok ? parseCardText(r.text) : null
      const cinfo = { r, card, grounding: groundingInfo(r) }
      if (card) {
        const { adjusted, reasons } = adjustConfidence(card, k.docs.length, info)
        cinfo.adjusted = adjusted; cinfo.reasons = reasons
        card.sources = { wikipedia: wiki.found ? { url: wiki.use.url, lang: wiki.use.lang, title: wiki.use.title, sections: wiki.use.sectionHeads } : null, google_search: v === 'B' ? { used: cinfo.grounding.used, queries: cinfo.grounding.queries, sources: cinfo.grounding.sources } : null }
        cardsJson.push({ item_ids: [it.id], variant: v === 'A' ? 'wiki' : 'wiki+search', book: it.book, author: it.author, kakao: info, kakao_result_count: k.docs.length, wikipedia: card.sources.wikipedia, wiki_notes: wiki.notes, confidence_model: card.confidence, confidence_adjusted: adjusted, adjust_reasons: reasons, card })
      }
      entry.cards[v] = cinfo
      console.log(`#${it.id} 카드 ${v}: ${r.ok && card ? `${card.confidence} → ${cinfo.adjusted}${v === 'B' ? ` · 검색 ${cinfo.grounding.used ? `사용(쿼리 ${cinfo.grounding.queries.length})` : '미사용'}` : ''}` : `FAIL ${r.error ?? ''}`.slice(0, 120)} ${r.ms ?? 0}ms`)
      if (halted) break
    }
    // 밑줄 문장 확정 (위키 본문에 실제로 있는 문장만)
    if (!bookCache.has(cacheKey)) bookCache.set(cacheKey, entry)
  } else {
    for (const c of cardsJson.filter((x) => x.book === entry.forBook)) c.item_ids.push(it.id)
    console.log(`#${it.id} 카드: 재사용`)
  }
  if (halted) { console.log('429 → 중단하고 지금까지 결과 저장'); break }

  // 밑줄
  let underline = null
  const spec = UNDERLINE_SPECS[it.id]
  let underlineNote = ''
  if (spec) {
    underline = pickUnderline(spec, [entry.wiki.en, entry.wiki.ko, entry.wiki.use])
    underlineNote = underline ? `“${underline.text}” — 출처 ${underline.source} (${underline.url})` : `위키 본문에서 해당 문장을 찾지 못해 이 항목은 밑줄 없이 진행`
  }

  const tones = TONE_ORDER[it.id]
  const outs = {}
  const plan = []
  for (const v of ['A', 'B']) if (entry.cards[v]?.card) plan.push({ key: v, card: entry.cards[v], underline: null })
  if (underline && entry.cards.A?.card) plan.push({ key: 'AU', card: entry.cards.A, underline })
  for (const p of plan) {
    if (halted) break
    const conf = p.card.adjusted ?? 'low'
    const r = await makeReply(it, persona, tones, cardForReply(p.card.card, conf), p.underline)
    if (r.status === 429) halted = true
    let parsed = null
    try { parsed = JSON.parse(r.text) } catch { /* 표에서 실패 표시 */ }
    const issues = r.ok && parsed ? check(parsed, it, persona, conf) : ['응답 없음']
    add(replyStats[p.key], r)
    if (issues.length) replyStats[p.key].issues++
    outs[p.key] = { r, parsed, issues, conf }
    console.log(`#${it.id} ${persona.name} 답장 ${p.key}: ${r.ok ? 'OK' : 'FAIL'} ${r.ms ?? 0}ms 형식문제 ${issues.length}`)
  }
  blind.push({ id: it.id, first: outs.A?.parsed?.lines?.[0]?.text ?? '(없음)', who: persona.name })

  const cardBlock = (label, c) => {
    if (!c) return `- **${label}:** (만들지 않음)`
    if (!c.card) return `- **${label}:** ❌ 카드 생성 실패: ${c.r?.ok ? 'JSON 파싱 실패' : c.r?.error}`
    const card = c.card
    return [
      `- **${label} · confidence:** ${card.confidence} → **${c.adjusted}**${c.reasons.length ? ` (보정: ${c.reasons.join(', ')})` : ' (보정 없음)'}`,
      `  - identity: known=${card.identity?.known} · match=${card.identity?.match} · 저자 ${card.identity?.author_from_memory || '(없음)'} · 원제 ${card.identity?.original_title || '(없음)'} · 초판 ${card.identity?.first_published_year || '?'}`,
      `  - premise: ${card.premise}`,
      `  - 주제: ${(card.themes ?? []).join(' / ') || '(없음)'}`,
      `  - 인물: ${(card.characters ?? []).map((x) => `${x.name}(${x.role}) ${x.desc}`).join(' / ') || '(없음)'}`,
      `  - 토론거리: ${(card.debate_points ?? []).map((d) => d.question).join(' / ') || '(없음)'}`,
      `  - 스포 구간 라벨: ${(card.spoiler_zones ?? []).map((z) => z.label).join(', ') || '(없음)'}`,
      `  - unsure: ${(card.unsure ?? []).join(' / ') || '(없음)'}`,
      `  - 영어 섞임: ${englishLeak(card) || '없음'}`,
    ].join('\n')
  }
  const w = entry.wiki
  const wikiLine = w.found
    ? `**위키 출처:** [${w.use.lang === 'ko' ? '한국어' : '영어'} 위키백과 「${w.use.title}」](${w.use.url}) · 사용 섹션: ${w.use.sectionHeads.join(', ') || '소개만'}${w.notes.length ? ` · 비고: ${w.notes.join(', ')}` : ''}`
    : `**위키 출처:** ❌ 문서 없음${w.notes.length ? ` (${w.notes.join(', ')})` : ''}`
  const gB = entry.cards.B?.grounding
  const searchLine = !entry.cards.B
    ? `**검색(Google Search 그라운딩):** 사용 안 함 — ${grounding.reason || '꺼짐'}`
    : entry.cards.B.card ? `**검색(Google Search 그라운딩):** ${gB.used ? `✅ 사용됨 · 검색어 ${gB.queries.length}개: ${gB.queries.map((q) => `“${q}”`).join(', ')} · 출처 ${gB.sources.length}곳(${gB.sources.slice(0, 5).join(', ')})` : '켜 놓았지만 이 호출에서는 검색을 하지 않음'}`
      : `**검색(Google Search 그라운딩):** ❌ 실패 — ${entry.cards.B.r?.error ?? ''}`

  const cellOf = (key) => (outs[key] ? `${renderReply(outs[key].r, outs[key].parsed, outs[key].issues)}<br><br>${cell(usageText(outs[key].r))}` : '-')
  cmpRows.push({ id: it.id, v3: V3[it.id]?.lines ?? null, A: outs.A?.parsed?.lines?.map((l) => l.text) ?? [], B: outs.B?.parsed?.lines?.map((l) => l.text) ?? [], AU: outs.AU?.parsed?.lines?.map((l) => l.text) ?? [], issues: { A: outs.A?.issues ?? [], B: outs.B?.issues ?? [], AU: outs.AU?.issues ?? [] } })

  sections.push([
    `### ${it.id}. ${persona.name} · 『${it.book}』 (${it.author})`,
    '',
    `> ${it.reflection}`,
    '',
    ...(underline || spec ? [`> **밑줄 친 문장:** ${underlineNote}`, ''] : []),
    `- **check:** ${it.check}`,
    `- **expected_tone:** ${it.expected_tone} · 선택지 tone 순서: ${tones.join(' → ')}`,
    `- **카카오:** ${info.title ? `${info.title} / ${info.authors} / ${info.publisher} / ${info.datetime}` : `결과 없음 (${k.error ?? '검색 0건'})`}`,
    `- ${wikiLine}${reused ? ' · 같은 책 카드 재사용' : ''}`,
    `- ${searchLine}`,
    `- v3 카드 confidence: ${V3[it.id]?.conf ?? '?'}`,
    '',
    '**책 카드**',
    '',
    cardBlock('위키 카드(A)', entry.cards.A),
    cardBlock('위키+검색 카드(B)', entry.cards.B),
    '',
    '| v3 (직전, 카카오만) | v4 위키 카드 | v4 위키+검색 카드 | v4 위키 카드 + 밑줄 |',
    '|---|---|---|---|',
    `| ${V3[it.id]?.cellMd ?? '-'} | ${cellOf('A')} | ${cellOf('B')} | ${cellOf('AU')} |`,
    '',
  ].join('\n'))
}

// ---------- 리포트 ----------
const now = new Date()
const p2 = (n) => String(n).padStart(2, '0')
const stamp = `${now.getFullYear()}${p2(now.getMonth() + 1)}${p2(now.getDate())}-${p2(now.getHours())}${p2(now.getMinutes())}`
const avg = (s) => (s.ok ? (s.ms / s.ok / 1000).toFixed(1) + '초' : '-')
const row = (label, s, showIssues = true) => `| ${label} | ${s.ok}/${s.ok + s.fail} | ${avg(s)} | ${s.prompt} | ${s.out} | ${s.thoughts} | ${s.total} | ${showIssues ? s.issues : '-'} |`
const wikiFound = [...bookCache.values()].filter((e) => e.wiki.found)
const len = (a) => (a && a.length ? a.join('').length : null)
const mean = (xs) => (xs.length ? Math.round(xs.reduce((a, b) => a + b, 0) / xs.length) : '-')
const report = [
  `# LLM 비교 테스트 v4 — 책 카드에 위키백과(+검색) 붙이기${ITEM_FROM ? ` (이어서 실행: ${ITEM_FROM}번~)` : ''}`,
  '',
  `실행: ${now.toLocaleString('ko-KR')} · 모델: ${MODEL.id} 하나(책 카드·답장) · 입력 16건은 v3와 같음(길이 규칙도 동일: 줄 120자 / 합 320자 / 선택지 30자 / 물음표 2개) · v3 비교 대상: \`${V3_FILE}\``,
  '',
  '**v4 변경:** (1) 카드 생성 전에 위키백과(한국어 먼저, 없거나 줄거리·인물·주제 섹션이 없으면 영어)에서 해당 섹션 텍스트를 가져와 카드 프롬프트에 넣음 — 문서가 없으면 “없음”으로 기록 · (2) 같은 카드 호출에 Google Search 그라운딩을 켠 카드(B)를 따로 만들어 비교 · (3) 일부 책(1·2번)에 사용자가 밑줄 친 문장 필드 추가 — 문장은 위키 본문에 실제로 있는 것을 그대로 뽑음(코스모스는 본문에서 인용할 만한 문장을 못 찾아 제외).',
  '',
  ...(halted ? ['> ⚠️ **429(한도)로 중간에 중단됨** — 성공한 호출까지만 저장했어요.', ''] : []),
  ...(notes.length ? ['## 실행 중 기록', '', ...[...new Set(notes)].map((n) => `- ${n}`), ''] : []),
  `- Google Search 그라운딩: ${grounding.enabled ? `사용 가능${grounding.mode ? ` (방식: ${grounding.mode === 'schema' ? '응답 스키마와 함께' : '스키마 없이 텍스트 JSON'})` : ''}` : `사용 불가 — ${grounding.reason}`}`,
  `- 위키 문서를 찾은 책: ${wikiFound.length}/${bookCache.size}권 (${[...bookCache.values()].map((e) => `${e.forBook}: ${e.wiki.found ? (e.wiki.use.lang === 'ko' ? 'ko' : 'en') : '없음'}`).join(', ')})`,
  '',
  '## 요약',
  '',
  '| 단계 | 성공 | 평균 응답 시간 | 입력 토큰 합 | 출력 토큰 합 | 생각 토큰 합 | 전체 토큰 합 | 형식 검사 문제 건수 |',
  '|---|---|---|---|---|---|---|---|',
  row(`책 카드 A (위키) — 책 ${bookCache.size}권`, cardStatsA, false),
  row('책 카드 B (위키+검색)', cardStatsB, false),
  row('답장 — 위키 카드(A)', replyStats.A),
  row('답장 — 위키+검색 카드(B)', replyStats.B),
  row('답장 — 위키 카드 + 밑줄(AU)', replyStats.AU),
  '',
  `직전 v3 요약: 책 카드 15/15 · 평균 2.9초 · 합계 23,682 토큰 / 답장 16/16 · 평균 2.1초 · 합계 36,018 토큰 · 형식 검사 문제 10건`,
  '',
  '## v3 → v4 길이 비교 (답장 lines 글자 수)',
  '',
  '| # | v3 | v4 위키(A) | v4 위키+검색(B) | v4 밑줄(AU) |',
  '|---|---|---|---|---|',
  ...cmpRows.map((c) => `| ${c.id} | ${len(c.v3) ?? '-'} | ${len(c.A) ?? '-'} | ${len(c.B) ?? '-'} | ${len(c.AU) ?? '-'} |`),
  `| 평균 | ${mean(cmpRows.map((c) => len(c.v3)).filter((x) => x))} | ${mean(cmpRows.map((c) => len(c.A)).filter((x) => x))} | ${mean(cmpRows.map((c) => len(c.B)).filter((x) => x))} | ${mean(cmpRows.map((c) => len(c.AU)).filter((x) => x))} |`,
  '',
  '형식 검사 기준은 v3와 같습니다(120/320/30자·물음표 2개). 말투·사실 정확성·구체성은 항목별 check 와 아래 읽기 메모를 보고 판단하세요.',
  '',
  '## 항목별 결과',
  '',
  ...sections,
  '## 블라인드 말투 확인',
  '',
  '아래는 위키 카드(A) 답장의 첫 줄만 이름 없이 나열한 것입니다.',
  '',
  '| # | 첫 줄 |',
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
const outFile = path.join(outDir, `llm-compare-v4${ITEM_FROM ? '-part2' : ''}-${stamp}.md`)
const cardFile = path.join(outDir, ITEM_FROM ? 'book-cards-v4-part2.json' : 'book-cards-v4.json')
fs.writeFileSync(outFile, redact(report), 'utf8')
fs.writeFileSync(cardFile, redact(JSON.stringify(cardsJson, null, 2)), 'utf8')
console.log('결과 파일:', outFile)
console.log('책 카드 JSON:', cardFile)
