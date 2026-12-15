import { useEffect, useState } from 'react'
import { parseStoryLine } from '../lib/story'
import HeroineImage from './HeroineImage'

interface Props {
  heroineCode: string
  lines: string[]
  onFinish: () => void
  pose?: string
}

/** 비주얼노벨 대사창. 탭하면 글자 다 보이기 → 한 번 더 탭하면 다음 줄 */
export default function StoryPlayer({ heroineCode, lines, onFinish, pose }: Props) {
  const [index, setIndex] = useState(0)
  const [shown, setShown] = useState(0)
  const line = parseStoryLine(lines[index] ?? '')
  const typing = shown < line.text.length

  useEffect(() => {
    setShown(0)
  }, [index])

  useEffect(() => {
    if (!typing) return
    const t = setTimeout(() => setShown((s) => s + 1), 35)
    return () => clearTimeout(t)
  }, [shown, typing])

  const advance = () => {
    if (typing) {
      setShown(line.text.length)
    } else if (index < lines.length - 1) {
      setIndex(index + 1)
    } else {
      onFinish()
    }
  }

  return (
    <div className="story" onClick={advance}>
      <HeroineImage code={heroineCode} pose={pose} className="story-art" />
      <div className="story-box">
        {line.speaker && <div className="story-speaker">{line.speaker}</div>}
        <p className="story-text">{line.text.slice(0, shown)}</p>
        {!typing && <span className="story-next">▼</span>}
      </div>
      <button className="story-skip" onClick={(e) => { e.stopPropagation(); onFinish() }}>건너뛰기</button>
    </div>
  )
}
