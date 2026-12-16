import { StrictMode, useMemo, useState } from 'react'
import { createRoot } from 'react-dom/client'
import type { CardCollection as Collection, CardRarity, CardView, HeroineCards } from './api/types'
import CardCollection from './components/cards/CardCollection'
import CardReveal from './components/cards/CardReveal'
import './styles/global.css'

/**
 * 백엔드 없이 호감도 단계 → 카드 획득 → 도감을 보는 시험 페이지 (npm run build:card-demo).
 * 카드 데이터는 백엔드 CardCatalog / AffectionStage 와 같은 값을 손으로 옮겨 둔 것.
 */
const STAGES = [
  { t: 0, name: '처음 만난 사이', rarity: null, unlocks: [] as string[] },
  { t: 10, name: '아는 부원', rarity: 'R', unlocks: ['로비 대사가 늘어나요'] },
  { t: 25, name: '책 친구', rarity: 'R', unlocks: ['이 부원이 책을 추천해 줘요'] },
  { t: 45, name: '독서 메이트', rarity: 'SR', unlocks: ['사복 의상', '개인 이벤트 1: 같이 서점 가기'] },
  { t: 70, name: '특별한 사이', rarity: 'SR', unlocks: ['이름으로 불러 줘요', '개인 이벤트 2: 동아리방에 단둘이'] },
  { t: 100, name: '둘도 없는 사이', rarity: 'SAR', unlocks: ['특별 의상', '마지막 이벤트'] },
]
const CHAERIN: [string, string, string | null][] = [
  ['관찰 개시', '흠, 또 왔네. 네 독서 패턴, 슬슬 보이기 시작했어.', '/assets/heroines/chaerin/standing.webp'],
  ['추리 노트', '다음 책은 내가 골라 줄게. 결말은 절대 먼저 말 안 해.', '/assets/heroines/chaerin/standing.webp'],
  ['서점의 탐정', '이 서점 추리 코너 동선은 다 외웠어. 따라와.', null],
  ['단서는 너', '요즘 제일 궁금한 미스터리가 하나 있어. …너야.', null],
  ['마지막 페이지', '트릭은 다 풀었어. 남은 건 네 대답 하나뿐이야.', '/assets/heroines/chaerin/unlock.webp'],
]
const OTHERS = [
  ['seoha', '윤서하', 'LITERATURE'], ['ara', '서아라', 'SF_FANTASY'], ['jiwoo', '민지우', 'ESSAY_POETRY'],
  ['soeun', '백소은', 'HUMANITIES_SCIENCE'], ['history', null, 'HISTORY_ART'], ['otaku', null, 'SUBCULTURE'],
  ['business', null, 'BUSINESS_SELFHELP'],
] as const

const stageOf = (a: number) => STAGES.reduce((s, x, i) => (a >= x.t ? i : s), 0)

function cardsFor(code: string, name: string | null, genre: string, affection: number, seen: Set<string>): CardView[] {
  const owned = stageOf(affection)
  return [1, 2, 3, 4, 5].map((stage) => {
    const st = STAGES[stage]
    const has = stage <= owned
    const c = code === 'chaerin' ? CHAERIN[stage - 1] : ['공용 카드 ' + stage, '', null]
    const key = `${code}-${stage}`
    return {
      code: key, heroineCode: code, heroineName: name, genreCode: genre, stage, stageName: st.name, threshold: st.t,
      rarity: st.rarity as CardRarity, unlocks: st.unlocks, owned: has, isNew: has && !seen.has(key),
      obtainedAt: has ? new Date().toISOString() : null,
      title: has ? c[0] : null, quote: has ? c[1] : null, art: has ? c[2] : null,
    }
  })
}

function group(code: string, name: string | null, genre: string, unlocked: boolean, affection: number, seen: Set<string>): HeroineCards {
  const stage = stageOf(affection)
  return {
    heroineCode: code, heroineName: name, genreCode: genre, unlocked, affection, stage, stageName: STAGES[stage].name,
    nextThreshold: stage < 5 ? STAGES[stage + 1].t : null, cards: cardsFor(code, name, genre, affection, seen),
  }
}

function Demo() {
  const [affection, setAffection] = useState(0)
  const [seen, setSeen] = useState<Set<string>>(new Set())
  const [queue, setQueue] = useState<CardView[]>([])
  const [tab, setTab] = useState(0)

  const data: Collection = useMemo(() => {
    const heroines = [
      group('chaerin', '한채린', 'MYSTERY', true, affection, seen),
      ...OTHERS.map(([c, n, g]) => group(c, n, g, false, 0, seen)),
    ]
    return { owned: heroines.reduce((n, h) => n + h.cards.filter((x) => x.owned).length, 0), total: 40, heroines }
  }, [affection, seen])

  const gain = (n: number) => {
    const before = stageOf(affection)
    const after = stageOf(Math.min(120, affection + n))
    setAffection((a) => Math.min(120, a + n))
    if (after > before) {
      const all = cardsFor('chaerin', '한채린', 'MYSTERY', 120, new Set())
      setQueue(all.filter((c) => c.stage > before && c.stage <= after).map((c) => ({ ...c, isNew: true })))
    }
  }
  const preview = (stage: number) => {
    const c = cardsFor('chaerin', '한채린', 'MYSTERY', 120, new Set())[stage - 1]
    setQueue([c])
  }
  const reset = () => { setAffection(0); setSeen(new Set()); setTab((t) => t + 1) }

  return (
    <div className="app-frame card-demo-frame">
      <div className="shell-main" style={{ height: '100%' }}>
        <div className="page">
          <header className="page-header"><h1>카드 도감 시험</h1></header>
          <div className="demo-panel">
            <p>채린 호감도 <b>{affection}</b> · {stageOf(affection)}단계 {STAGES[stageOf(affection)].name}</p>
            <div className="row">
              <button className="primary" onClick={() => gain(4)}>독후감 (+4)</button>
              <button onClick={() => gain(1)}>대화 (+1)</button>
              <button onClick={() => gain(25)}>+25</button>
              <button onClick={reset}>처음부터</button>
            </div>
            <div className="row">
              <span className="muted">연출만 보기</span>
              <button onClick={() => preview(1)}>R</button>
              <button onClick={() => preview(3)}>SR</button>
              <button onClick={() => preview(5)}>SAR</button>
            </div>
            <p className="muted">카드를 누르면 크게 보이고, 마우스나 손가락으로 끌면 홀로가 움직여요.</p>
          </div>
          <CardCollection key={tab} data={data} initial="chaerin" />
        </div>
      </div>
      {queue.length > 0 && (
        <CardReveal cards={queue} onSeen={(c) => setSeen((s) => new Set(s).add(c.code))} onDone={() => setQueue([])} />
      )}
    </div>
  )
}

createRoot(document.getElementById('root')!).render(<StrictMode><Demo /></StrictMode>)
