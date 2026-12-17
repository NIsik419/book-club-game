import { poseForExpression } from '../components/HeroineImage'

/**
 * 대본 JSON (src/scripts/) 읽기. 형식은 src/scripts/README.md.
 * 빌드할 때 번들에 같이 들어가서 서버 없이도 읽힘.
 */

export interface ScriptSay {
  /** 부원 code, "player", 또는 null(나레이션) */
  speaker: string | null
  expr?: string
  text: string
  /** 이름칸을 이걸로 덮어씀 (자기소개 전 "???") */
  name?: string
}

export interface ScriptChoice {
  choice: { text: string; lines: ScriptLine[] }[]
}

export type ScriptLine = ScriptSay | ScriptChoice

export interface ScriptHook {
  title: string
  author: string
  query: string
}

export interface Scene {
  id: string
  type: 'prologue' | 'first_meet' | string
  heroine: string
  background?: string
  title?: string
  lines: ScriptLine[]
  hook?: ScriptHook
}

export interface Bubble {
  speaker: string
  expr?: string
  text: string
}

export interface TutorialScript {
  id: string
  heroine: string
  bubbles: Record<string, Bubble>
}

export interface ScriptVars {
  nickname?: string | null
  bookTitle?: string | null
}

const files = import.meta.glob('../scripts/**/*.json', { eager: true, import: 'default' }) as Record<string, unknown>

export const isChoice = (l: ScriptLine): l is ScriptChoice => 'choice' in l

/** "prologue" 또는 "first_meet.{code}" */
export function getScene(id: string): Scene | undefined {
  const path = id.startsWith('first_meet.')
    ? `../scripts/first_meet/${id.slice('first_meet.'.length)}.json`
    : `../scripts/${id}.json`
  return files[path] as Scene | undefined
}

/** 부원 첫 만남. 서하는 첫 만남이 곧 프롤로그 */
export function firstMeetScene(code: string): Scene | undefined {
  return code === 'seoha' ? getScene('prologue') : getScene(`first_meet.${code}`)
}

export const tutorialScript = files['../scripts/tutorial.json'] as TutorialScript | undefined

/** 대본이 없는 부원용: 서버의 옛 "화자|대사" 줄을 장면으로 */
export function legacyScene(heroine: string, lines: string[]): Scene {
  return {
    id: `legacy.${heroine}`,
    type: 'first_meet',
    heroine,
    lines: lines.map((line) => {
      const i = line.indexOf('|')
      return i < 0
        ? { speaker: null, text: line }
        : { speaker: null, name: line.slice(0, i), text: line.slice(i + 1) }
    }),
  }
}

/** {nickname}, {bookTitle} 채우기 */
export function fillText(text: string, vars: ScriptVars): string {
  return text
    .replace(/\{nickname\}/g, vars.nickname?.trim() || '신입')
    .replace(/\{bookTitle\}/g, vars.bookTitle?.trim() || '그 책')
}

/** 표정 → 그림 이름. normal 이나 없으면 standing */
export function poseFor(expr?: string | null): string {
  return poseForExpression(expr)
}

/** 이름칸: "윤서하" → "서하". 세 글자 한글 이름만 줄이고 나머지(가칭 등)는 그대로 */
export function shortName(full: string | null | undefined): string | null {
  if (!full) return null
  return /^[가-힣]{3}$/.test(full) ? full.slice(1) : full
}
