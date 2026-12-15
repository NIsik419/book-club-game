export interface StoryLine {
  speaker: string
  text: string
}

/** 서버 스토리 한 줄 "화자|대사" → {speaker, text}. 화자 없으면 나레이션 */
export function parseStoryLine(line: string): StoryLine {
  const i = line.indexOf('|')
  if (i < 0) return { speaker: '', text: line }
  return { speaker: line.slice(0, i), text: line.slice(i + 1) }
}
