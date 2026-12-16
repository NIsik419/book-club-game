import { useEffect, useRef, useState } from 'react'
import * as THREE from 'three'
import { RoomEnvironment } from 'three/examples/jsm/environments/RoomEnvironment.js'
import type { UserBook, UserBookStatus } from '../api/types'
import { IS_DEMO } from '../demo/demoMode'

export interface LibraryShelf3DProps {
  books: UserBook[]
  loading: boolean
  tab: UserBookStatus
  heroineByGenre: Record<string, string>
  onTabChange: (tab: UserBookStatus) => void
  onOpenBook: (bookId: number) => void
  onOpenRecommendations: () => void
  onEmptyAction: () => void
  onWebGLError: () => void
}

interface GenreDef {
  code: string
  name: string
  color: string
}

const GENRES: readonly GenreDef[] = [
  { code: 'LITERATURE', name: '문학', color: '#f5b942' },
  { code: 'MYSTERY', name: '추리', color: '#9b6bff' },
  { code: 'SF_FANTASY', name: 'SF·판타지', color: '#4cc3ff' },
  { code: 'ESSAY_POETRY', name: '에세이·시', color: '#ff8fb6' },
  { code: 'HUMANITIES_SCIENCE', name: '인문·과학', color: '#36dcc4' },
  { code: 'HISTORY_ART', name: '역사·예술', color: '#e8495e' },
  { code: 'SUBCULTURE', name: '만화', color: '#c4f43a' },
  { code: 'BUSINESS_SELFHELP', name: '경제경영', color: '#ff9a3c' },
]

const GENRE_MAP: Record<string, GenreDef> = Object.fromEntries(GENRES.map((g) => [g.code, g]))

const CLASSIC_GENRES = new Set(['LITERATURE', 'HISTORY_ART', 'HUMANITIES_SCIENCE'])

/** 등록된 책의 책등 색 (isbn13/제목 기반 결정적 선택) */
const SPINE_PALETTE = [
  '#e9d8b4', '#c64b3b', '#2f4f6f', '#2b5aa8', '#d8d2c2', '#3d4a3a',
  '#1f2a44', '#8b1e2b', '#b5332e', '#34363c', '#b8452a', '#e8b038',
  '#6eaac7', '#d9883a', '#e7b9a6', '#24395e', '#1d6e5c', '#6d2333',
  '#c9a227', '#4b6f44', '#5a3b24', '#7a5478',
]

/** 동아리 기존 장서(장식용)의 차분한 색 */
const FILL_COLORS = [
  '#5b3a29', '#2f3b2f', '#3c2f2a', '#6b5b45', '#283041',
  '#6e2a26', '#4a4036', '#7d6a48', '#30302c', '#594034',
]

const SERIF = '"Gowun Batang", serif'

/** 책장 치수 (미터 단위, shelf-test.html 과 동일) */
const S = { W: 1.72, H: 2.06, D: 0.34, side: 0.04, div: 0.03, board: 0.03, plinth: 0.08, crown: 0.05, back: 0.012 }
const INNER_L = -S.W / 2 + S.side
const INNER_R = S.W / 2 - S.side
const COL_X: [number, number][] = [[INNER_L, -S.div / 2], [S.div / 2, INNER_R]]
const FLOOR0 = S.plinth + S.board
const CEIL0 = S.H - S.crown - S.board
const CH = (CEIL0 - FLOOR0 - 3 * S.board) / 4
const FRONT = S.D / 2
const BACKZ = -S.D / 2 + S.back
const FOV = 32
const TAN = Math.tan(THREE.MathUtils.degToRad(FOV / 2))

type ShelfMode = 'over' | 'cell' | 'book'
type BindingStyle = 'printed' | 'cloth' | 'leather'

interface BookDims { t: number; h: number; d: number }
interface ShelfBookMeta {
  book: UserBook
  color: string
  genreDef: GenreDef
  dims: BookDims
  cell: CellInfo
  rest: { p: THREE.Vector3; r: THREE.Euler }
  cover?: THREE.CanvasTexture
}

interface CellInfo extends GenreDef {
  i: number
  r: number
  c: number
  x0: number
  x1: number
  y0: number
  y1: number
  w: number
  h: number
  cx: number
  cy: number
  count: number
  member?: string
  plateMat?: THREE.MeshStandardMaterial
}

interface CameraView { pos: THREE.Vector3; tgt: THREE.Vector3 }
interface CameraAnim { from: CameraView; to: CameraView; t: number; dur: number; done?: () => void }
interface MeshTween { t: number; dur: number; fn: (k: number) => void; res: () => void }

interface SceneApi {
  syncBooks: (books: UserBook[], heroineByGenre: Record<string, string>) => void
  closeBook: () => Promise<void>
  goOverview: () => void
  openBookById: (id: number) => void
}

function hashStr(s: string): number {
  let h = 2166136261
  for (const ch of s) h = Math.imul(h ^ ch.charCodeAt(0), 16777619) >>> 0
  return h
}

function createRng(seed: number): () => number {
  let s = seed | 0
  return () => {
    s = (s + 0x6d2b79f5) | 0
    let t = Math.imul(s ^ (s >>> 15), 1 | s)
    t = (t + Math.imul(t ^ (t >>> 7), 61 | t)) ^ t
    return ((t ^ (t >>> 14)) >>> 0) / 4294967296
  }
}

function lum(hex: string): number {
  const v = [1, 3, 5]
    .map((i) => parseInt(hex.slice(i, i + 2), 16) / 255)
    .map((x) => (x <= 0.03928 ? x / 12.92 : ((x + 0.055) / 1.055) ** 2.4))
  return 0.2126 * v[0] + 0.7152 * v[1] + 0.0722 * v[2]
}

function inkOn(hex: string): string {
  return lum(hex) > 0.3 ? '#22150c' : '#f6ead3'
}

function shade(hex: string, delta: number): string {
  const c = new THREE.Color(hex)
  c.offsetHSL(0, 0, delta)
  return '#' + c.getHexString()
}

function ease(t: number): number {
  return t < 0.5 ? 4 * t * t * t : 1 - Math.pow(-2 * t + 2, 3) / 2
}

function easeOut(t: number): number {
  return 1 - Math.pow(1 - t, 3)
}

function mkCanvas(w: number, h: number): [HTMLCanvasElement, CanvasRenderingContext2D] {
  const c = document.createElement('canvas')
  c.width = w
  c.height = h
  const ctx = c.getContext('2d')!
  return [c, ctx]
}

function spineColorFor(book: UserBook): string {
  const h = hashStr(book.isbn13 || `${book.id}:${book.title}`)
  return SPINE_PALETTE[h % SPINE_PALETTE.length]
}

function genreForBook(book: UserBook): GenreDef {
  if (book.genreCode && GENRE_MAP[book.genreCode]) return GENRE_MAP[book.genreCode]
  // 장르 미분류 책은 부장(문학) 칸에 함께 꽂아 빠지지 않게 함
  return GENRES[0]
}

function styleForBook(book: UserBook): BindingStyle {
  const h = hashStr(book.isbn13 || String(book.id))
  if (book.genreCode && CLASSIC_GENRES.has(book.genreCode)) {
    return h % 3 === 0 ? 'leather' : h % 3 === 1 ? 'cloth' : 'printed'
  }
  return h % 5 === 0 ? 'cloth' : 'printed'
}

function dimsForBook(book: UserBook): BookDims {
  const hh = hashStr(book.isbn13 || String(book.id))
  const long = book.title.length > 8
  const h = 0.25 + ((hh % 1000) / 1000) * 0.09
  const t = long
    ? 0.044 + (((hh >> 4) % 100) / 100) * 0.016
    : 0.032 + (((hh >> 4) % 100) / 100) * 0.018
  const d = Math.min(S.D - 0.06, h * 0.7)
  return { t, h, d }
}

function drawVertical(
  x: CanvasRenderingContext2D,
  text: string,
  cx: number,
  top: number,
  bottom: number,
  maxW: number,
  color: string,
  weight = 700,
) {
  const chars = [...text]
  const cols = chars.length > 9 ? 2 : 1
  const perCol = Math.ceil(chars.length / cols)
  const avail = bottom - top
  let fs = Math.min((maxW / cols) * 0.82, (avail / Math.max(1, perCol)) * 0.92)
  fs = Math.max(fs, 8)
  x.fillStyle = color
  x.textAlign = 'center'
  x.textBaseline = 'middle'
  x.font = `${weight} ${fs}px ${SERIF}`
  const step = Math.min(fs * 1.04, avail / Math.max(1, perCol))
  const used = step * perCol
  for (let c = 0; c < cols; c++) {
    const colX = cols === 1 ? cx : cx + (c === 0 ? 1 : -1) * fs * 0.52
    const part = chars.slice(c * perCol, (c + 1) * perCol)
    let yy = top + (avail - used) / 2 + step / 2
    for (const ch of part) {
      if (ch === ' ') {
        yy += step * 0.45
        continue
      }
      x.fillText(ch, colX, yy)
      yy += step
    }
  }
}

function disposeObjectTree(root: THREE.Object3D, sharedMaterials: Set<THREE.Material>) {
  root.traverse((obj) => {
    if (obj instanceof THREE.Mesh) {
      obj.geometry?.dispose()
      const mats = Array.isArray(obj.material) ? obj.material : [obj.material]
      for (const m of mats) {
        if (!m || sharedMaterials.has(m)) continue
        const std = m as THREE.MeshStandardMaterial
        std.map?.dispose()
        std.metalnessMap?.dispose()
        std.roughnessMap?.dispose()
        std.bumpMap?.dispose()
        m.dispose()
      }
    }
  })
}

export default function LibraryShelf3D({
  books,
  loading,
  tab,
  heroineByGenre,
  onTabChange,
  onOpenBook,
  onOpenRecommendations,
  onEmptyAction,
  onWebGLError,
}: LibraryShelf3DProps) {
  const wrapRef = useRef<HTMLDivElement>(null)
  const canvasRef = useRef<HTMLCanvasElement>(null)
  const sceneApiRef = useRef<SceneApi | null>(null)
  const onOpenBookRef = useRef(onOpenBook)
  const onWebGLErrorRef = useRef(onWebGLError)
  onOpenBookRef.current = onOpenBook
  onWebGLErrorRef.current = onWebGLError

  const booksRef = useRef(books)
  const heroineMapRef = useRef(heroineByGenre)
  const lastSyncedRef = useRef<{ books: UserBook[]; heroines: Record<string, string> } | null>(null)
  booksRef.current = books
  heroineMapRef.current = heroineByGenre

  const [ready, setReady] = useState(false)
  const [mode, setMode] = useState<ShelfMode>('over')
  const [selectedBook, setSelectedBook] = useState<UserBook | null>(null)
  const [interacted, setInteracted] = useState(false)
  const [cardVisible, setCardVisible] = useState(false)

  // Three.js 장면 초기화 (마운트당 1회)
  useEffect(() => {
    const wrap = wrapRef.current
    const canvas = canvasRef.current
    if (!wrap || !canvas) return

    let aborted = false
    let rafId = 0
    const reduced = window.matchMedia('(prefers-reduced-motion: reduce)').matches

    const getSize = () => ({
      w: Math.max(1, wrap.clientWidth),
      h: Math.max(1, wrap.clientHeight),
    })
    const isCompact = () => {
      const { w, h } = getSize()
      return Math.min(w, h) < 500
    }
    const isPortrait = () => {
      const { w, h } = getSize()
      return w < 540 && h > w
    }

    let renderer: THREE.WebGLRenderer
    try {
      renderer = new THREE.WebGLRenderer({ canvas, antialias: true, powerPreference: 'high-performance' })
      if (!renderer.getContext()) throw new Error('No WebGL context')
    } catch {
      onWebGLErrorRef.current()
      return
    }

    const onContextLost = (e: Event) => {
      e.preventDefault()
      onWebGLErrorRef.current()
    }
    canvas.addEventListener('webglcontextlost', onContextLost)

    renderer.setPixelRatio(Math.min(window.devicePixelRatio || 1, isCompact() ? 1.75 : 2))
    renderer.outputColorSpace = THREE.SRGBColorSpace
    renderer.toneMapping = THREE.ACESFilmicToneMapping
    renderer.toneMappingExposure = 1.25
    renderer.shadowMap.enabled = true
    renderer.shadowMap.type = THREE.PCFSoftShadowMap
    const maxAniso = renderer.capabilities.getMaxAnisotropy()

    const toTex = (cv: HTMLCanvasElement, isColor = true) => {
      const t = new THREE.CanvasTexture(cv)
      if (isColor) t.colorSpace = THREE.SRGBColorSpace
      t.anisotropy = Math.min(8, maxAniso)
      return t
    }

    const scene = new THREE.Scene()
    scene.background = new THREE.Color('#1c120b')

    const pmrem = new THREE.PMREMGenerator(renderer)
    const roomEnv = new RoomEnvironment()
    const envRT = pmrem.fromScene(roomEnv, 0.04)
    scene.environment = envRT.texture
    scene.environmentIntensity = 0.32
    roomEnv.dispose()

    const initSize = getSize()
    const camera = new THREE.PerspectiveCamera(FOV, initSize.w / initSize.h, 0.05, 40)

    // 조명: 창문에서 들어오는 따뜻한 키 라이트 + 은은한 림 라이트
    scene.add(new THREE.HemisphereLight(0xffe9cc, 0x3a2414, 0.75))
    const fill = new THREE.DirectionalLight(0xffe2c0, 0.85)
    fill.position.set(0.4, 1.3, 5)
    fill.target.position.set(0, 1, 0)
    scene.add(fill, fill.target)

    const key = new THREE.DirectionalLight(0xffd29a, 2.7)
    key.position.set(-1.7, 3.1, 3.8)
    key.target.position.set(0, 1.0, 0)
    key.castShadow = true
    const shadowRes = isCompact() ? 1024 : 2048
    key.shadow.mapSize.set(shadowRes, shadowRes)
    Object.assign(key.shadow.camera, { left: -1.3, right: 1.3, top: 1.4, bottom: -1.3, near: 1, far: 9 })
    key.shadow.bias = -0.0005
    key.shadow.normalBias = 0.015
    scene.add(key, key.target)

    const rim = new THREE.DirectionalLight(0xa8bcff, 0.35)
    rim.position.set(2.5, 2, 1.5)
    scene.add(rim)

    const lamp = new THREE.PointLight(0xffb866, 0.9, 3.2, 2)
    lamp.position.set(0, 1.75, 0.9)
    scene.add(lamp)

    // 절차적 호두나무 텍스처
    const makeWoodSet = (seed: number, base: string, dark: string, light: string) => {
      const W = 512
      const H = 1024
      const r = createRng(seed)
      const [c, x] = mkCanvas(W, H)
      const [g, y] = mkCanvas(W, H)
      x.fillStyle = base
      x.fillRect(0, 0, W, H)
      y.fillStyle = '#9a9a9a'
      y.fillRect(0, 0, W, H)
      for (let i = 0; i < 6; i++) {
        const gx = x.createLinearGradient(0, 0, W, 0)
        const p = r()
        gx.addColorStop(0, 'rgba(0,0,0,0)')
        gx.addColorStop(p, i % 2 ? 'rgba(40,20,8,.16)' : 'rgba(170,110,60,.12)')
        gx.addColorStop(1, 'rgba(0,0,0,0)')
        x.fillStyle = gx
        x.fillRect(0, 0, W, H)
      }
      for (let i = 0; i < 150; i++) {
        const x0 = r() * W
        const amp = 2 + r() * 10
        const freq = 0.004 + r() * 0.012
        const ph = r() * 6.28
        const w = 0.6 + r() * 2.2
        const a = 0.08 + r() * 0.22
        const col = r() < 0.75 ? dark : light
        x.strokeStyle = col
        x.globalAlpha = a
        x.lineWidth = w
        y.strokeStyle = col === dark ? '#d4d4d4' : '#707070'
        y.globalAlpha = a * 1.2
        y.lineWidth = w
        x.beginPath()
        y.beginPath()
        for (let v = 0; v <= H; v += 8) {
          const px = x0 + Math.sin(v * freq + ph) * amp + Math.sin(v * freq * 3.1 + ph * 2) * amp * 0.25
          if (v === 0) { x.moveTo(px, v); y.moveTo(px, v) }
          else { x.lineTo(px, v); y.lineTo(px, v) }
        }
        x.stroke()
        y.stroke()
      }
      for (let k = 0; k < 2; k++) {
        const cx = W * (0.25 + r() * 0.5)
        const cy = H * (0.2 + r() * 0.6)
        for (let j = 0; j < 14; j++) {
          x.globalAlpha = 0.07 + r() * 0.08
          x.strokeStyle = dark
          x.lineWidth = 1 + r() * 1.5
          x.beginPath()
          x.ellipse(cx, cy, 10 + j * 9, 60 + j * 38, 0, 0, Math.PI * 2)
          x.stroke()
        }
      }
      x.globalAlpha = 1
      for (let i = 0; i < 5000; i++) {
        x.fillStyle = `rgba(25,12,5,${0.08 + r() * 0.18})`
        x.fillRect(r() * W, r() * H, 1, 2 + r() * 4)
      }
      x.globalAlpha = 1
      y.globalAlpha = 1
      const map = toTex(c)
      const rough = toTex(g, false)
      map.wrapS = map.wrapT = THREE.RepeatWrapping
      rough.wrapS = rough.wrapT = THREE.RepeatWrapping
      return { map, rough }
    }

    const woodMain = makeWoodSet(11, '#87532f', '#4a2a16', '#b07a4a')
    const woodBack = makeWoodSet(29, '#6e4426', '#3a210f', '#8f5d36')

    const woodMat = (
      set: { map: THREE.CanvasTexture; rough: THREE.CanvasTexture },
      lx: number,
      ly: number,
      vertical: boolean,
      tint = 0xffffff,
    ) => {
      const s = 1.4
      const m = new THREE.MeshStandardMaterial({ color: tint, roughness: 0.62, metalness: 0, envMapIntensity: 0.6 })
      const tiles = (along: number, across: number): [number, number] => [Math.max(0.15, across / 0.45), Math.max(0.15, along / s)]
      const setup = (t: THREE.CanvasTexture) => {
        const cl = t.clone()
        cl.needsUpdate = true
        cl.center.set(0.5, 0.5)
        if (vertical) {
          const [a, b] = tiles(ly, lx)
          cl.repeat.set(a, b)
        } else {
          cl.rotation = Math.PI / 2
          const [a, b] = tiles(lx, ly)
          cl.repeat.set(a, b)
        }
        cl.offset.set(Math.random(), Math.random())
        return cl
      }
      m.map = setup(set.map)
      m.roughnessMap = setup(set.rough)
      m.bumpMap = m.roughnessMap
      m.bumpScale = 0.6
      return m
    }

    // 공용 책장 페이지 텍스처
    const pageTex = (() => {
      const [c, x] = mkCanvas(128, 128)
      x.fillStyle = '#efe3c8'
      x.fillRect(0, 0, 128, 128)
      const r = createRng(5)
      for (let i = 0; i < 128; i++) {
        x.fillStyle = `rgba(120,95,60,${0.05 + r() * 0.14})`
        x.fillRect(i, 0, 1, 128)
      }
      const g = x.createLinearGradient(0, 0, 0, 128)
      g.addColorStop(0, 'rgba(120,90,50,.18)')
      g.addColorStop(0.5, 'rgba(0,0,0,0)')
      g.addColorStop(1, 'rgba(120,90,50,.18)')
      x.fillStyle = g
      x.fillRect(0, 0, 128, 128)
      return toTex(c)
    })()
    const pageMat = new THREE.MeshStandardMaterial({ map: pageTex, roughness: 0.95 })
    const sharedMaterials = new Set<THREE.Material>([pageMat])

    // 8개 장르 칸 정의
    const cells: CellInfo[] = GENRES.map((g, i) => {
      const r = i >> 1
      const c = i % 2
      const y0 = FLOOR0 + (3 - r) * (CH + S.board)
      const y1 = y0 + CH
      const [x0, x1] = COL_X[c]
      return {
        ...g,
        i,
        r,
        c,
        x0,
        x1,
        y0,
        y1,
        w: x1 - x0,
        h: CH,
        cx: (x0 + x1) / 2,
        cy: (y0 + y1) / 2,
        count: 0,
      }
    })

    // 책장 본체
    const shelf = new THREE.Group()
    scene.add(shelf)
    const addPart = (
      w: number,
      h: number,
      d: number,
      x: number,
      y: number,
      z: number,
      vertical: boolean,
      set = woodMain,
      tint?: number,
    ) => {
      const m = new THREE.Mesh(
        new THREE.BoxGeometry(w, h, d),
        woodMat(set, vertical ? d : w, vertical ? h : d, vertical, tint),
      )
      m.position.set(x, y, z)
      m.castShadow = m.receiveShadow = true
      shelf.add(m)
      return m
    }

    addPart(S.side, S.H - S.plinth, S.D, -S.W / 2 + S.side / 2, S.plinth + (S.H - S.plinth) / 2, 0, true)
    addPart(S.side, S.H - S.plinth, S.D, S.W / 2 - S.side / 2, S.plinth + (S.H - S.plinth) / 2, 0, true)
    addPart(S.div, CEIL0 - FLOOR0, S.D - 0.02, 0, (FLOOR0 + CEIL0) / 2, -0.01, true)
    addPart(S.W + 0.05, S.crown, S.D + 0.05, 0, S.H - S.crown / 2, 0.01, false, woodMain, 0xc9a38a)
    addPart(S.W + 0.04, S.plinth, S.D + 0.04, 0, S.plinth / 2, 0.01, false, woodMain, 0xb08a72)
    addPart(
      S.W - 2 * S.side,
      S.H - S.plinth - S.crown,
      S.back,
      0,
      S.plinth + (S.H - S.plinth - S.crown) / 2,
      -S.D / 2 + S.back / 2,
      true,
      woodBack,
      0xc9b19e,
    )
    for (let k = 0; k < 5; k++) {
      const y = k === 0 ? S.plinth + S.board / 2 : k === 4 ? CEIL0 + S.board / 2 : FLOOR0 + k * (CH + S.board) - S.board / 2
      addPart(S.W - 2 * S.side, S.board, S.D - 0.015, 0, y, 0, false)
      addPart(S.W - 2 * S.side, S.board * 0.55, 0.012, 0, y, FRONT - 0.002, false, woodMain, 0xd2b29a)
    }

    // 칸 내부 음영(AO)
    const aoTex = (() => {
      const [c, x] = mkCanvas(256, 256)
      const g = x.createRadialGradient(128, 150, 30, 128, 128, 190)
      g.addColorStop(0, 'rgba(10,5,2,0)')
      g.addColorStop(1, 'rgba(10,5,2,.5)')
      x.fillStyle = g
      x.fillRect(0, 0, 256, 256)
      const t = x.createLinearGradient(0, 0, 0, 70)
      t.addColorStop(0, 'rgba(10,5,2,.42)')
      t.addColorStop(1, 'rgba(10,5,2,0)')
      x.fillStyle = t
      x.fillRect(0, 0, 256, 70)
      return toTex(c)
    })()

    const hitPlanes: THREE.Mesh[] = []
    for (const c of cells) {
      const ao = new THREE.Mesh(
        new THREE.PlaneGeometry(c.w, c.h),
        new THREE.MeshBasicMaterial({ map: aoTex, transparent: true, depthWrite: false }),
      )
      ao.position.set(c.cx, c.cy, BACKZ + 0.002)
      shelf.add(ao)
      const fl = new THREE.Mesh(
        new THREE.PlaneGeometry(c.w, S.D * 0.7),
        new THREE.MeshBasicMaterial({ map: aoTex, transparent: true, depthWrite: false, opacity: 0.55 }),
      )
      fl.rotation.x = -Math.PI / 2
      fl.position.set(c.cx, c.y0 + 0.0015, BACKZ + S.D * 0.35)
      shelf.add(fl)

      // 각 칸 클릭 영역
      const hp = new THREE.Mesh(new THREE.PlaneGeometry(c.w, c.h), new THREE.MeshBasicMaterial({ visible: false }))
      hp.position.set(c.cx, c.cy, FRONT + 0.03)
      hp.userData = { cell: c }
      shelf.add(hp)
      hitPlanes.push(hp)
    }

    // 황동 명판
    const plateTexture = (c: CellInfo) => {
      const [cv, x] = mkCanvas(512, 80)
      const g = x.createLinearGradient(0, 0, 0, 80)
      g.addColorStop(0, '#f1d48f')
      g.addColorStop(0.45, '#b88a3a')
      g.addColorStop(0.55, '#a77a2e')
      g.addColorStop(1, '#e2bf72')
      x.fillStyle = g
      x.fillRect(0, 0, 512, 80)
      x.strokeStyle = 'rgba(60,35,10,.55)'
      x.lineWidth = 3
      x.strokeRect(6, 6, 500, 68)
      for (const sx of [22, 490]) {
        x.fillStyle = '#7a5520'
        x.beginPath()
        x.arc(sx, 40, 6, 0, 7)
        x.fill()
        x.strokeStyle = '#e8cf8c'
        x.lineWidth = 1.5
        x.beginPath()
        x.moveTo(sx - 4, 40)
        x.lineTo(sx + 4, 40)
        x.stroke()
      }
      x.fillStyle = c.color
      x.beginPath()
      x.arc(52, 40, 8, 0, 7)
      x.fill()
      x.strokeStyle = 'rgba(60,35,10,.6)'
      x.lineWidth = 1.5
      x.stroke()
      x.textBaseline = 'middle'
      x.textAlign = 'left'
      const label = c.member ? `${c.name} · ${c.member}` : c.name
      let fontSize = 34
      x.font = `700 ${fontSize}px ${SERIF}`
      while (x.measureText(label).width > 315 && fontSize > 22) {
        fontSize -= 2
        x.font = `700 ${fontSize}px ${SERIF}`
      }
      x.fillStyle = 'rgba(255,240,200,.55)'
      x.fillText(label, 72, 42)
      x.fillStyle = '#3a240c'
      x.fillText(label, 72, 40)
      x.textAlign = 'right'
      x.font = `400 28px ${SERIF}`
      x.fillStyle = '#3a240c'
      x.fillText(`${c.count}권`, 468, 41)
      return toTex(cv)
    }

    const plateGeo = new THREE.BoxGeometry(0.24, 0.034, 0.004)
    const plateEdgeMat = new THREE.MeshStandardMaterial({ color: 0x8a6428, metalness: 1, roughness: 0.4 })
    sharedMaterials.add(plateEdgeMat)
    for (const c of cells) {
      const face = new THREE.MeshStandardMaterial({ map: null, metalness: 0.85, roughness: 0.38, envMapIntensity: 1.2 })
      const m = new THREE.Mesh(plateGeo, [plateEdgeMat, plateEdgeMat, plateEdgeMat, plateEdgeMat, face, plateEdgeMat])
      m.position.set(c.cx, c.y0 - S.board / 2, FRONT + 0.006)
      m.castShadow = true
      shelf.add(m)
      c.plateMat = face
    }

    const refreshPlate = (c: CellInfo) => {
      if (!c.plateMat) return
      c.plateMat.map?.dispose()
      c.plateMat.map = plateTexture(c)
      c.plateMat.needsUpdate = true
    }

    // 바닥 그림자
    const contactTex = (() => {
      const [c, x] = mkCanvas(256, 128)
      const g = x.createRadialGradient(128, 64, 10, 128, 64, 128)
      g.addColorStop(0, 'rgba(8,4,2,.75)')
      g.addColorStop(0.55, 'rgba(8,4,2,.35)')
      g.addColorStop(1, 'rgba(8,4,2,0)')
      x.fillStyle = g
      x.fillRect(0, 0, 256, 128)
      return toTex(c)
    })()
    const floor = new THREE.Mesh(
      new THREE.PlaneGeometry(S.W * 1.5, S.D * 3),
      new THREE.MeshBasicMaterial({ map: contactTex, transparent: true, depthWrite: false }),
    )
    floor.rotation.x = -Math.PI / 2
    floor.position.set(0.05, 0.002, 0.05)
    scene.add(floor)

    // 배경 도서관 그림 (비동기 로드)
    const addBackdrop = (img: HTMLImageElement) => {
      if (aborted) return
      const cw = 1600
      const ch = Math.round((cw * img.height) / img.width)
      const [c, x] = mkCanvas(cw, ch)
      x.filter = 'blur(4px) brightness(.78) saturate(.92)'
      x.drawImage(img, -10, -10, cw + 20, ch + 20)
      x.filter = 'none'
      const pxPerM = 261 / (img.width / cw)
      // 폰 가로(844x390 등 넓은 비율)에서도 좌우 빈 여백이 보이지 않게 넉넉히 펼침
      const coverScale = 1.32
      const w = (cw / pxPerM) * coverScale
      const h = (ch / pxPerM) * coverScale
      const t = toTex(c)
      const backdrop = new THREE.Mesh(new THREE.PlaneGeometry(w, h), new THREE.MeshBasicMaterial({ map: t, toneMapped: false }))
      const sx = img.width
      const sy = img.height
      backdrop.position.set(((sx / 2 - (1195 * sx) / 2380) / 261) * coverScale, 0.99 + (((915 * sy) / 1530 - sy / 2) / 261) * coverScale, -3)
      scene.add(backdrop)
    }

    // 책등·표지 텍스처 생성
    const spineTextures = (
      id: string,
      title: string,
      color: string,
      dims: { t: number; h: number },
      opts: { style: BindingStyle; title?: string | false; author?: string; accent: string },
    ) => {
      const PPM = 1900
      const W = Math.max(40, Math.round(dims.t * PPM))
      const H = Math.round(dims.h * PPM)
      const [c, x] = mkCanvas(W, H)
      const [mc, mx] = mkCanvas(W, H)
      const [rc, rx] = mkCanvas(W, H)
      const r = createRng(hashStr(id || title || 'x'))
      const style = opts.style
      x.fillStyle = color
      x.fillRect(0, 0, W, H)
      mx.fillStyle = '#000'
      mx.fillRect(0, 0, W, H)
      rx.fillStyle = style === 'leather' ? '#8c8c8c' : style === 'cloth' ? '#e0e0e0' : '#c4c4c4'
      rx.fillRect(0, 0, W, H)

      if (style === 'cloth') {
        for (let i = 0; i < H; i += 2) { x.fillStyle = `rgba(0,0,0,${0.03 + r() * 0.05})`; x.fillRect(0, i, W, 1) }
        for (let i = 0; i < W; i += 2) { x.fillStyle = `rgba(255,255,255,${0.02 + r() * 0.04})`; x.fillRect(i, 0, 1, H) }
      } else if (style === 'leather') {
        for (let i = 0; i < 650; i++) {
          x.fillStyle = `rgba(${r() < 0.5 ? '0,0,0' : '255,240,220'},${0.03 + r() * 0.06})`
          const s = 1 + r() * 4
          x.beginPath()
          x.arc(r() * W, r() * H, s, 0, 7)
          x.fill()
        }
        for (const f of [0.16, 0.3, 0.7, 0.84]) {
          const yy = H * f
          const g = x.createLinearGradient(0, yy - 6, 0, yy + 6)
          g.addColorStop(0, 'rgba(0,0,0,.25)')
          g.addColorStop(0.5, 'rgba(255,230,190,.25)')
          g.addColorStop(1, 'rgba(0,0,0,.3)')
          x.fillStyle = g
          x.fillRect(0, yy - 6, W, 12)
        }
      } else {
        const d = hashStr(id) % 4
        if (d === 0) { x.fillStyle = shade(color, -0.12); x.fillRect(0, H * 0.78, W, H * 0.22) }
        if (d === 1) { x.fillStyle = opts.accent; x.fillRect(0, H * 0.08, W, H * 0.012) }
        if (d === 2) { x.fillStyle = shade(color, 0.12); x.fillRect(0, 0, W, H * 0.12) }
      }

      const foil = style !== 'printed' && lum(color) < 0.35
      const titleCol = foil ? '#d9b25e' : inkOn(color)
      const gold = (yy: number, hh: number) => {
        const g = x.createLinearGradient(0, yy, 0, yy + hh)
        g.addColorStop(0, '#f3d58c')
        g.addColorStop(0.5, '#b98a36')
        g.addColorStop(1, '#e9c779')
        x.fillStyle = g
        x.fillRect(W * 0.08, yy, W * 0.84, hh)
        mx.fillStyle = '#fff'
        mx.fillRect(W * 0.08, yy, W * 0.84, hh)
        rx.fillStyle = '#4a4a4a'
        rx.fillRect(W * 0.08, yy, W * 0.84, hh)
      }
      if (foil) {
        gold(H * 0.05, H * 0.006)
        gold(H * 0.066, H * 0.003)
        gold(H * 0.93, H * 0.006)
      }
      if (opts.title !== false) {
        const label = opts.title || title
        const top = H * (foil ? 0.11 : 0.07)
        const bottom = H * (opts.author ? 0.74 : 0.86)
        drawVertical(x, label, W / 2, top, bottom, W * 0.86, titleCol)
        if (foil) {
          drawVertical(mx, label, W / 2, top, bottom, W * 0.86, '#fff')
          drawVertical(rx, label, W / 2, top, bottom, W * 0.86, '#555')
        }
        if (opts.author) {
          x.globalAlpha = 0.85
          drawVertical(x, [...opts.author].slice(0, 6).join(''), W / 2, H * 0.77, H * 0.9, W * 0.5, titleCol, 400)
          x.globalAlpha = 1
        }
        x.fillStyle = titleCol
        x.globalAlpha = 0.7
        x.beginPath()
        x.arc(W / 2, H * 0.955, Math.min(W * 0.13, 9), 0, 7)
        x.fill()
        x.globalAlpha = 1
      }
      const g = x.createLinearGradient(0, 0, W, 0)
      g.addColorStop(0, 'rgba(0,0,0,.42)')
      g.addColorStop(0.18, 'rgba(0,0,0,.06)')
      g.addColorStop(0.42, 'rgba(255,245,225,.12)')
      g.addColorStop(0.75, 'rgba(0,0,0,.06)')
      g.addColorStop(1, 'rgba(0,0,0,.45)')
      x.fillStyle = g
      x.fillRect(0, 0, W, H)

      const w = x.createLinearGradient(0, 0, 0, H)
      w.addColorStop(0, 'rgba(255,240,215,.22)')
      w.addColorStop(0.025, 'rgba(0,0,0,0)')
      w.addColorStop(0.975, 'rgba(0,0,0,0)')
      w.addColorStop(1, 'rgba(20,10,4,.35)')
      x.fillStyle = w
      x.fillRect(0, 0, W, H)
      for (let i = 0; i < 14; i++) {
        x.fillStyle = `rgba(255,245,230,${0.04 + r() * 0.08})`
        x.fillRect(r() < 0.5 ? r() * W * 0.15 : W - r() * W * 0.15, r() * H, 1 + r() * 2, 4 + r() * 20)
      }
      return { map: toTex(c), metal: toTex(mc, false), rough: toTex(rc, false) }
    }

    const coverTexture = (meta: ShelfBookMeta) => {
      const { book, color, genreDef, dims } = meta
      const PPM = 1500
      const W = Math.round(dims.d * PPM)
      const H = Math.round(dims.h * PPM)
      const [c, x] = mkCanvas(W, H)
      const r = createRng(hashStr(book.isbn13 || String(book.id)) + 3)
      const fg = inkOn(color)

      const drawFallbackCover = () => {
        x.fillStyle = color
        x.fillRect(0, 0, W, H)
        const kind = hashStr(book.isbn13 || String(book.id)) % 4
        x.save()
        x.globalAlpha = 0.9
        if (kind === 0) {
          x.fillStyle = shade(color, lum(color) > 0.3 ? -0.18 : 0.16)
          x.beginPath()
          x.arc(W * 0.62, H * 0.58, W * 0.3, 0, 7)
          x.fill()
        } else if (kind === 1) {
          x.strokeStyle = fg
          x.globalAlpha = 0.25
          for (let i = 0; i < 9; i++) {
            x.lineWidth = 2
            x.beginPath()
            x.moveTo(0, H * 0.45 + i * 14)
            x.lineTo(W, H * 0.4 + i * 14 + r() * 20)
            x.stroke()
          }
        } else if (kind === 2) {
          x.fillStyle = genreDef.color
          x.globalAlpha = 0.85
          x.fillRect(0, H * 0.62, W, H * 0.05)
        } else {
          x.fillStyle = shade(color, -0.1)
          x.fillRect(W * 0.1, H * 0.3, W * 0.8, H * 0.42)
          x.strokeStyle = fg
          x.globalAlpha = 0.4
          x.lineWidth = 2
          x.strokeRect(W * 0.13, H * 0.33, W * 0.74, H * 0.36)
        }
        x.restore()
        x.fillStyle = fg
        x.textAlign = 'left'
        x.textBaseline = 'alphabetic'
        const fs = Math.min(W * 0.13, 34)
        x.font = `700 ${fs}px ${SERIF}`
        const words = book.title.split(' ')
        const lines: string[] = []
        let cur = ''
        for (const wd of words) {
          const t2 = cur ? `${cur} ${wd}` : wd
          if (x.measureText(t2).width > W * 0.8 && cur) { lines.push(cur); cur = wd }
          else cur = t2
        }
        if (cur) lines.push(cur)
        lines.slice(0, 4).forEach((l, i) => x.fillText(l, W * 0.1, H * 0.16 + i * fs * 1.25, W * 0.8))
        x.font = `400 ${fs * 0.48}px ${SERIF}`
        x.globalAlpha = 0.85
        x.fillText(book.author, W * 0.1, H * 0.16 + Math.min(lines.length, 4) * fs * 1.25 + fs * 0.35, W * 0.8)
        x.globalAlpha = 1
        const g = x.createLinearGradient(0, 0, W * 0.08, 0)
        g.addColorStop(0, 'rgba(0,0,0,.35)')
        g.addColorStop(1, 'rgba(0,0,0,0)')
        x.fillStyle = g
        x.fillRect(0, 0, W * 0.08, H)
      }

      drawFallbackCover()
      const texture = toTex(c)

      // 실제 카카오 표지 URL 이 CORS 를 허용하면 3D 표지에도 바로 덮어 그림
      if (book.coverUrl) {
        const img = new Image()
        img.crossOrigin = 'anonymous'
        img.onload = () => {
          if (aborted) return
          try {
            x.drawImage(img, 0, 0, W, H)
            const g = x.createLinearGradient(0, 0, W * 0.08, 0)
            g.addColorStop(0, 'rgba(0,0,0,.35)')
            g.addColorStop(1, 'rgba(0,0,0,0)')
            x.fillStyle = g
            x.fillRect(0, 0, W * 0.08, H)
            texture.needsUpdate = true
          } catch {
            // CORS 제한 시 기본 표지 유지
          }
        }
        img.src = book.coverUrl
      }

      return texture
    }

    const createBookMesh = (
      id: string,
      title: string,
      color: string,
      dims: BookDims,
      opts: { style: BindingStyle; title?: string | false; author?: string; accent: string },
    ) => {
      const sp = spineTextures(id, title, color, dims, opts)
      const side = new THREE.MeshStandardMaterial({ color: shade(color, -0.05), roughness: 0.75 })
      const spine = new THREE.MeshStandardMaterial({
        map: sp.map,
        metalnessMap: sp.metal,
        metalness: 1,
        roughnessMap: sp.rough,
        roughness: 1,
        envMapIntensity: 0.9,
      })
      const mats = [side, side.clone(), pageMat, pageMat, spine, pageMat]
      const m = new THREE.Mesh(new THREE.BoxGeometry(dims.t, dims.h, dims.d), mats)
      m.castShadow = m.receiveShadow = true
      return m
    }

    const placeUpright = (m: THREE.Mesh, dims: BookDims, x: number, c: CellInfo, r: () => number) => {
      m.position.set(x + dims.t / 2, c.y0 + dims.h / 2, FRONT - 0.022 - dims.d / 2)
      m.rotation.set(0, (r() - 0.5) * 0.02, 0)
    }

    // 책·소품만 담는 그룹 (책 목록이 바뀌면 여기만 갈아끼움)
    const booksGroup = new THREE.Group()
    shelf.add(booksGroup)
    let realMeshes: THREE.Mesh[] = []

    const addBookend = (x: number, c: CellInfo) => {
      const g = new THREE.Group()
      const mat = new THREE.MeshStandardMaterial({ color: 0x6a4a1c, metalness: 0.9, roughness: 0.35 })
      const up = new THREE.Mesh(new THREE.BoxGeometry(0.006, 0.17, 0.11), mat)
      up.position.set(0.003, 0.085, 0)
      const base = new THREE.Mesh(new THREE.BoxGeometry(0.07, 0.004, 0.11), mat)
      base.position.set(-0.035, 0.002, 0)
      up.castShadow = up.receiveShadow = true
      base.castShadow = base.receiveShadow = true
      g.add(up, base)
      g.position.set(x, c.y0, FRONT - 0.1)
      booksGroup.add(g)
      return 0.012
    }

    const addStack = (x: number, c: CellInfo, r: () => number, count: number) => {
      let y = c.y0
      let maxL = 0
      for (let i = 0; i < count; i++) {
        const L = 0.22 + r() * 0.07
        const th = 0.024 + r() * 0.02
        const d = Math.min(S.D - 0.07, L * 0.68)
        const col = FILL_COLORS[(r() * FILL_COLORS.length) | 0]
        const sp = spineTextures(`stack${c.i}-${i}`, '', col, { t: th, h: L }, {
          style: r() < 0.5 ? 'cloth' : 'leather',
          title: false,
          accent: '#c9a24a',
        })
        sp.map.center.set(0.5, 0.5); sp.map.rotation = Math.PI / 2
        sp.metal.center.set(0.5, 0.5); sp.metal.rotation = Math.PI / 2
        sp.rough.center.set(0.5, 0.5); sp.rough.rotation = Math.PI / 2
        const spine = new THREE.MeshStandardMaterial({
          map: sp.map, metalnessMap: sp.metal, metalness: 1, roughnessMap: sp.rough, roughness: 1,
        })
        const side = new THREE.MeshStandardMaterial({ color: shade(col, -0.06), roughness: 0.8 })
        const m = new THREE.Mesh(new THREE.BoxGeometry(L, th, d), [pageMat, pageMat, side, side.clone(), spine, pageMat])
        m.position.set(x + L / 2 + (r() - 0.5) * 0.012, y + th / 2, FRONT - 0.03 - d / 2)
        m.rotation.y = (r() - 0.5) * 0.08
        m.castShadow = m.receiveShadow = true
        booksGroup.add(m)
        y += th
        maxL = Math.max(maxL, L)
      }
      return { w: maxL + 0.012, top: y }
    }

    const addProp = (x: number, y: number, r: () => number) => {
      if (r() < 0.5) {
        const cup = new THREE.Mesh(
          new THREE.CylinderGeometry(0.03, 0.026, 0.06, 20),
          new THREE.MeshStandardMaterial({ color: 0xd9cbb3, roughness: 0.35 }),
        )
        cup.position.set(x, y + 0.03, FRONT - 0.12)
        cup.castShadow = true
        booksGroup.add(cup)
        const leafMat = new THREE.MeshStandardMaterial({ color: 0x4f6b3a, roughness: 0.7 })
        for (let i = 0; i < 7; i++) {
          const l = new THREE.Mesh(new THREE.SphereGeometry(0.012, 8, 6), leafMat)
          l.scale.set(1, 0.45, 1.8)
          l.position.set(x + (r() - 0.5) * 0.05, y + 0.07 + r() * 0.05, FRONT - 0.12 + (r() - 0.5) * 0.04)
          l.rotation.set(r() * 3, r() * 3, r() * 3)
          l.castShadow = true
          booksGroup.add(l)
        }
      } else {
        const cand = new THREE.Mesh(
          new THREE.CylinderGeometry(0.018, 0.018, 0.08, 18),
          new THREE.MeshStandardMaterial({ color: 0xf1e6cf, roughness: 0.6 }),
        )
        cand.position.set(x, y + 0.04, FRONT - 0.12)
        cand.castShadow = true
        booksGroup.add(cand)
        const dish = new THREE.Mesh(
          new THREE.CylinderGeometry(0.035, 0.035, 0.006, 20),
          new THREE.MeshStandardMaterial({ color: 0x8a6428, metalness: 0.9, roughness: 0.35 }),
        )
        dish.position.set(x, y + 0.003, FRONT - 0.12)
        dish.castShadow = true
        booksGroup.add(dish)
      }
    }

    // 카메라 & 상태
    const cam: CameraView = { pos: new THREE.Vector3(), tgt: new THREE.Vector3() }
    let anim: CameraAnim | null = null
    const tweens: MeshTween[] = []
    const par = { x: 0, y: 0, tx: 0, ty: 0 }

    let curMode: ShelfMode = 'over'
    let prevMode: ShelfMode = 'over'
    let zoomCell: CellInfo | null = null
    let openMesh: THREE.Mesh | null = null
    let busy = false

    const setShelfMode = (m: ShelfMode, c: CellInfo | null = null) => {
      curMode = m
      zoomCell = c
      setMode(m)
    }

    const overviewView = (): CameraView => {
      const { w, h } = getSize()
      const a = w / h
      const compact = isCompact()
      const f = compact ? 0.87 : 0.85
      const dH = (S.H / 2 + 0.05) / TAN / f
      const dW = (S.W / 2 + 0.06) / (TAN * a) / 0.94
      const d = Math.max(dH, dW)
      // 상단 바·하단 탭바와 겹치지 않게 시선 높이를 살짝 조정
      return {
        pos: new THREE.Vector3(0, S.H / 2 + 0.07, FRONT + d),
        tgt: new THREE.Vector3(0, S.H / 2 + 0.02, 0),
      }
    }

    const cellView = (c: CellInfo): CameraView => {
      const { w, h } = getSize()
      const a = w / h
      const topUI = 56 / h
      const botUI = 26 / h
      const dW = (c.w / 2 + 0.03) / (TAN * a) / 0.9
      const dH = (c.h / 2 + 0.035) / TAN / Math.max(0.55, 0.86 - topUI - botUI)
      const d = Math.max(dW, dH)
      return {
        pos: new THREE.Vector3(c.cx, c.cy + 0.06, FRONT + d),
        tgt: new THREE.Vector3(c.cx, c.cy + 0.005, 0),
      }
    }

    const goTo = (v: CameraView, dur = 0.72) => {
      const d = reduced ? 0.01 : dur
      return new Promise<void>((res) => {
        anim = { from: { pos: cam.pos.clone(), tgt: cam.tgt.clone() }, to: v, t: 0, dur: d, done: res }
      })
    }

    const tween = (dur: number, fn: (k: number) => void) => {
      const d = reduced ? 0.01 : dur
      return new Promise<void>((res) => {
        tweens.push({ t: 0, dur: d, fn, res })
      })
    }

    // 책 열 때 배경 어둡게
    const dim = new THREE.Mesh(
      new THREE.PlaneGeometry(1, 1),
      new THREE.MeshBasicMaterial({ color: 0x0c0704, transparent: true, opacity: 0, depthWrite: false }),
    )
    dim.renderOrder = 5
    dim.visible = false
    scene.add(dim)

    const bookStage = (m: THREE.Mesh) => {
      const meta = m.userData as ShelfBookMeta
      const { w, h } = getSize()
      const a = w / h
      const portrait = isPortrait()
      const fillRatio = portrait ? 0.42 : 0.64
      const dist = meta.dims.h / fillRatio / 2 / TAN
      const fwd = new THREE.Vector3().subVectors(cam.tgt, cam.pos).normalize()
      const right = new THREE.Vector3().crossVectors(fwd, camera.up).normalize()
      const up = new THREE.Vector3().crossVectors(right, fwd)
      const visW = 2 * dist * TAN * a
      const visH = 2 * dist * TAN
      const pos = cam.pos.clone().addScaledVector(fwd, dist)
      if (portrait) {
        pos.addScaledVector(up, visH * 0.16)
      } else {
        const cardShare = Math.min(0.45, (Math.min(330, w * 0.42) + 36) / w)
        pos.addScaledVector(right, -(visW * cardShare) / 2).addScaledVector(up, -meta.dims.h * 0.02)
      }
      return { pos, fwd, dist }
    }

    const openBook = async (m: THREE.Mesh) => {
      if (busy) return
      busy = true
      openMesh = m
      setInteracted(true)
      const meta = m.userData as ShelfBookMeta
      const mats = m.material as THREE.Material[]
      if (!meta.cover) {
        meta.cover = coverTexture(meta)
        mats[0]?.dispose()
        mats[0] = new THREE.MeshStandardMaterial({ map: meta.cover, roughness: 0.55, envMapIntensity: 0.7 })
      }
      prevMode = curMode
      setShelfMode('book', zoomCell)
      setSelectedBook(meta.book)

      const p0 = m.position.clone()
      await tween(0.26, (k) => { m.position.z = p0.z + easeOut(k) * 0.13 })
      if (aborted || openMesh !== m) { busy = false; return }

      const { w, h } = getSize()
      const st = bookStage(m)
      dim.visible = true
      dim.position.copy(cam.pos).addScaledVector(st.fwd, st.dist + 0.06)
      dim.lookAt(cam.pos)
      const dv = 2 * (st.dist + 0.06) * TAN * 1.3
      dim.scale.set((dv * w) / h, dv, 1)

      const p1 = m.position.clone()
      const q0 = m.quaternion.clone()
      const q1 = new THREE.Quaternion().setFromEuler(new THREE.Euler(0, -Math.PI / 2 + 0.16, 0))
      const camQ = new THREE.Quaternion().setFromRotationMatrix(new THREE.Matrix4().lookAt(cam.pos, cam.tgt, camera.up))
      q1.premultiply(camQ)
      m.renderOrder = 6

      const dimMat = dim.material as THREE.MeshBasicMaterial
      await tween(0.56, (k) => {
        const e = ease(k)
        m.position.lerpVectors(p1, st.pos, e)
        m.position.y += Math.sin(e * Math.PI) * 0.04
        m.quaternion.slerpQuaternions(q0, q1, e)
        dimMat.opacity = 0.62 * e
      })
      if (aborted || openMesh !== m) { busy = false; return }
      setCardVisible(true)
      busy = false
    }

    const closeBook = async () => {
      if (busy || !openMesh) return
      busy = true
      const m = openMesh
      const meta = m.userData as ShelfBookMeta
      setCardVisible(false)
      const p1 = m.position.clone()
      const q1 = m.quaternion.clone()
      const out = meta.rest.p.clone()
      out.z += 0.13
      const qr = new THREE.Quaternion().setFromEuler(meta.rest.r)
      const dimMat = dim.material as THREE.MeshBasicMaterial
      await tween(0.5, (k) => {
        const e = ease(k)
        m.position.lerpVectors(p1, out, e)
        m.quaternion.slerpQuaternions(q1, qr, e)
        dimMat.opacity = 0.62 * (1 - e)
      })
      dim.visible = false
      await tween(0.22, (k) => { m.position.z = out.z - easeOut(k) * 0.13 })
      m.position.copy(meta.rest.p)
      m.rotation.copy(meta.rest.r)
      m.renderOrder = 0
      openMesh = null
      setSelectedBook(null)
      busy = false
      setShelfMode(prevMode === 'cell' ? 'cell' : 'over', prevMode === 'cell' ? zoomCell : null)
    }

    const resetOpenImmediately = () => {
      if (openMesh) {
        dim.visible = false
        ;(dim.material as THREE.MeshBasicMaterial).opacity = 0
        openMesh = null
      }
      busy = false
      setCardVisible(false)
      setSelectedBook(null)
      if (curMode === 'book') {
        setShelfMode(prevMode === 'cell' && zoomCell ? 'cell' : 'over', prevMode === 'cell' ? zoomCell : null)
      }
    }

    const buildAllCompartments = (userBooks: UserBook[], hMap: Record<string, string>) => {
      resetOpenImmediately()
      // 이전 책·소품 정리
      disposeObjectTree(booksGroup, sharedMaterials)
      booksGroup.clear()
      realMeshes = []

      const byCell = new Map<string, UserBook[]>()
      for (const c of cells) byCell.set(c.code, [])
      for (const b of userBooks) {
        const g = genreForBook(b)
        byCell.get(g.code)!.push(b)
      }

      for (const c of cells) {
        c.member = hMap[c.code]
        const list = byCell.get(c.code) ?? []
        c.count = list.length

        const r = createRng(1000 + c.i * 77)
        const availW = c.w - 0.028

        // 사용자 책들의 기본 크기 계산 후 칸을 넘치면 두께만 살짝 줄여 전부 들어가게 함
        const rawDims = list.map((b) => dimsForBook(b))
        const rawTotalW = rawDims.reduce((sum, d) => sum + d.t + 0.004, 0)
        const scaleT = rawTotalW > availW ? Math.max(0.45, availW / rawTotalW) : 1

        let x = c.x0 + 0.014
        const wantLeftStack = r() < 0.45 && rawTotalW < availW - 0.32
        if (wantLeftStack) {
          const st = addStack(x, c, r, 2 + ((r() * 2) | 0))
          if (r() < 0.5 && st.top < c.y1 - 0.12) addProp(x + 0.11, st.top, r)
          x += st.w + 0.01
        }

        // 사용자 등록 책 배치 (터치 가능)
        list.forEach((b, idx) => {
          const baseDims = rawDims[idx]
          const dims: BookDims = {
            t: Math.max(0.018, baseDims.t * scaleT),
            h: baseDims.h,
            d: baseDims.d,
          }
          if (x + dims.t > c.x1 - 0.008) return
          const col = spineColorFor(b)
          const style = styleForBook(b)
          const m = createBookMesh(b.isbn13 || String(b.id), b.title, col, dims, {
            style,
            author: b.author,
            accent: c.color,
          })
          placeUpright(m, dims, x, c, r)
          const meta: ShelfBookMeta = {
            book: b,
            color: col,
            genreDef: c,
            dims,
            cell: c,
            rest: { p: m.position.clone(), r: m.rotation.clone() },
          }
          m.userData = meta
          booksGroup.add(m)
          realMeshes.push(m)
          x += dims.t + 0.002 + r() * 0.0025
        })

        // 여유 공간이 있으면 북엔드 + 동아리 장식 책 + 기대선 책/소품 배치
        if (list.length > 0 && c.x1 - x > 0.08) {
          x += addBookend(x + 0.004, c) + 0.006
        }

        const target = c.x0 + c.w * (0.68 + r() * 0.08)
        const series = r() < 0.5
        const sCol = FILL_COLORS[(r() * FILL_COLORS.length) | 0]
        const sH = 0.29 + r() * 0.03
        let n = 1
        while (x < target - 0.05 && n <= 8) {
          const t = 0.03 + r() * 0.018
          if (x + t > c.x1 - 0.02) break
          const col = series ? sCol : FILL_COLORS[(r() * FILL_COLORS.length) | 0]
          const h = series ? sH : 0.25 + r() * 0.08
          const dims: BookDims = { t, h, d: Math.min(S.D - 0.06, h * 0.7) }
          const numeral = series ? ['Ⅰ', 'Ⅱ', 'Ⅲ', 'Ⅳ', 'Ⅴ', 'Ⅵ', 'Ⅶ'][n - 1] || '' : ''
          const m = createBookMesh(`f${c.i}-${n}`, numeral, col, dims, {
            style: series ? 'leather' : r() < 0.5 ? 'cloth' : 'printed',
            title: series ? numeral : false,
            accent: '#c9a24a',
          })
          placeUpright(m, dims, x, c, r)
          booksGroup.add(m)
          x += t + 0.002
          n++
        }

        const room = c.x1 - x - 0.006
        const lh = 0.26 + r() * 0.06
        const lt = 0.032 + r() * 0.012
        const ang = 0.16 + r() * 0.12
        const foot = lt * Math.cos(ang) + lh * Math.sin(ang)
        if (room > foot + 0.01 && r() < 0.75) {
          const dims: BookDims = { t: lt, h: lh, d: Math.min(S.D - 0.06, lh * 0.7) }
          const col = FILL_COLORS[(r() * FILL_COLORS.length) | 0]
          const m = createBookMesh(`lean${c.i}`, '', col, dims, { style: 'cloth', title: false, accent: '#c9a24a' })
          const cx = c.x1 - 0.002 - ((lt / 2) * Math.cos(ang) + (lh / 2) * Math.sin(ang))
          const cy = c.y0 + ((lh / 2) * Math.cos(ang) + (lt / 2) * Math.sin(ang))
          m.position.set(cx, cy, FRONT - 0.022 - dims.d / 2)
          m.rotation.z = -ang
          booksGroup.add(m)
        } else if (room > 0.25) {
          const st = addStack(c.x1 - 0.27, c, r, 2 + ((r() * 2) | 0))
          if (r() < 0.6 && st.top < c.y1 - 0.12) addProp(c.x1 - 0.14, st.top, r)
        }

        refreshPlate(c)
      }
    }

    // 입력 (레이캐스팅)
    const ray = new THREE.Raycaster()
    const ndc = new THREE.Vector2()
    let down: { x: number; y: number } | null = null

    const setNdcFromEvent = (e: PointerEvent) => {
      const rect = canvas.getBoundingClientRect()
      ndc.set(
        ((e.clientX - rect.left) / Math.max(1, rect.width)) * 2 - 1,
        -((e.clientY - rect.top) / Math.max(1, rect.height)) * 2 + 1,
      )
      return rect
    }

    const screenWidthOf = (m: THREE.Mesh, viewW: number) => {
      const { dims } = m.userData as ShelfBookMeta
      const a = m.position.clone().add(new THREE.Vector3(-dims.t / 2, 0, 0)).project(camera)
      const b = m.position.clone().add(new THREE.Vector3(dims.t / 2, 0, 0)).project(camera)
      return (Math.abs(b.x - a.x) / 2) * viewW
    }

    const onPointerMove = (e: PointerEvent) => {
      if (e.pointerType !== 'mouse') return
      const rect = setNdcFromEvent(e)
      par.tx = THREE.MathUtils.clamp(((e.clientX - rect.left) / Math.max(1, rect.width) - 0.5) * 2, -1, 1)
      par.ty = THREE.MathUtils.clamp(((e.clientY - rect.top) / Math.max(1, rect.height) - 0.5) * 2, -1, 1)
      if (busy) return
      ray.setFromCamera(ndc, camera)
      if (curMode === 'book' && openMesh) {
        const hit = ray.intersectObject(openMesh, false)
        canvas.style.cursor = hit.length ? 'pointer' : 'default'
        return
      }
      const bookHits = ray.intersectObjects(realMeshes, false)
      const cellHits = ray.intersectObjects(hitPlanes, false)
      canvas.style.cursor = bookHits.length || cellHits.length ? 'pointer' : 'default'
    }

    const onDeviceOrientation = (e: DeviceOrientationEvent) => {
      if (e.gamma == null || e.beta == null) return
      par.tx = THREE.MathUtils.clamp(e.gamma / 25, -1, 1)
      par.ty = THREE.MathUtils.clamp((e.beta - 45) / 25, -1, 1)
    }

    const onPointerDown = (e: PointerEvent) => {
      down = { x: e.clientX, y: e.clientY }
    }

    const onPointerUp = (e: PointerEvent) => {
      if (!down) return
      const moved = Math.hypot(e.clientX - down.x, e.clientY - down.y)
      down = null
      if (moved > 10 || busy) return
      const rect = setNdcFromEvent(e)
      ray.setFromCamera(ndc, camera)

      if (curMode === 'book' && openMesh) {
        const hit = ray.intersectObject(openMesh, false)
        if (hit.length) {
          const meta = openMesh.userData as ShelfBookMeta
          onOpenBookRef.current(meta.book.id)
        } else {
          void closeBook()
        }
        return
      }

      const bookHits = ray.intersectObjects(realMeshes, false)
      const cellHits = ray.intersectObjects(hitPlanes, false)
      const cell = (cellHits[0]?.object.userData?.cell ?? (bookHits[0]?.object.userData as ShelfBookMeta | undefined)?.cell) as CellInfo | undefined

      if (bookHits.length) {
        const m = bookHits[0].object as THREE.Mesh
        const meta = m.userData as ShelfBookMeta
        const w = screenWidthOf(m, rect.width)
        if ((curMode === 'cell' && zoomCell === meta.cell) || w >= 15) {
          void openBook(m)
          return
        }
      }
      if (cell) {
        setInteracted(true)
        if (zoomCell !== cell || curMode !== 'cell') {
          setShelfMode('cell', cell)
          void goTo(cellView(cell))
        }
        return
      }
      if (curMode === 'cell') {
        setShelfMode('over')
        void goTo(overviewView())
      }
    }

    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key !== 'Escape') return
      if (curMode === 'book') void closeBook()
      else if (curMode === 'cell') {
        setShelfMode('over')
        void goTo(overviewView())
      }
    }

    const handleResize = () => {
      const { w, h } = getSize()
      camera.aspect = w / h
      camera.updateProjectionMatrix()
      renderer.setPixelRatio(Math.min(window.devicePixelRatio || 1, isCompact() ? 1.75 : 2))
      renderer.setSize(w, h, false)
      if (curMode !== 'book') {
        const v = curMode === 'over' ? overviewView() : cellView(zoomCell || cells[0])
        cam.pos.copy(v.pos)
        cam.tgt.copy(v.tgt)
      }
    }

    const ro = new ResizeObserver(handleResize)
    ro.observe(wrap)
    canvas.addEventListener('pointerdown', onPointerDown)
    canvas.addEventListener('pointerup', onPointerUp)
    canvas.addEventListener('pointermove', onPointerMove)
    window.addEventListener('deviceorientation', onDeviceOrientation)
    window.addEventListener('keydown', onKeyDown)

    sceneApiRef.current = {
      syncBooks: (nextBooks, nextHeroines) => {
        buildAllCompartments(nextBooks, nextHeroines)
      },
      closeBook,
      goOverview: () => {
        if (busy) return
        setShelfMode('over')
        void goTo(overviewView())
      },
      openBookById: (id: number) => {
        const target = realMeshes.find((m) => (m.userData as ShelfBookMeta).book.id === id)
        if (target) void openBook(target)
      },
    }

    // 렌더 루프
    const clock = new THREE.Clock()
    const renderFrame = () => {
      if (aborted) return
      const dt = Math.min(clock.getDelta(), 0.05)
      if (anim) {
        anim.t += dt
        const k = Math.min(1, anim.t / anim.dur)
        const e = ease(k)
        cam.pos.lerpVectors(anim.from.pos, anim.to.pos, e)
        cam.tgt.lerpVectors(anim.from.tgt, anim.to.tgt, e)
        if (k >= 1) {
          const done = anim.done
          anim = null
          done?.()
        }
      }
      for (let i = tweens.length - 1; i >= 0; i--) {
        const tw = tweens[i]
        tw.t += dt
        const k = Math.min(1, tw.t / tw.dur)
        tw.fn(k)
        if (k >= 1) {
          tweens.splice(i, 1)
          tw.res()
        }
      }
      const amp = curMode === 'book' || reduced ? 0 : curMode === 'over' ? 0.06 : 0.025
      par.x += (par.tx * amp - par.x) * Math.min(1, dt * 4)
      par.y += (par.ty * amp - par.y) * Math.min(1, dt * 4)
      camera.position.set(cam.pos.x + par.x, cam.pos.y - par.y * 0.6, cam.pos.z)
      camera.lookAt(cam.tgt)
      renderer.render(scene, camera)
      rafId = requestAnimationFrame(renderFrame)
    }

    // 부트
    const boot = async () => {
      handleResize()
      try {
        await Promise.race([
          Promise.all([document.fonts.load(`700 40px ${SERIF}`), document.fonts.load(`400 40px ${SERIF}`)]),
          new Promise((r) => setTimeout(r, 2000)),
        ])
      } catch {
        // 폰트 로드 실패해도 기본 서체로 진행
      }
      if (aborted) return

      buildAllCompartments(booksRef.current, heroineMapRef.current)
      lastSyncedRef.current = { books: booksRef.current, heroines: heroineMapRef.current }

      // 배경 그림은 비동기로 얹어 초기 렌더링을 막지 않음
      const bgImg = new Image()
      bgImg.src = `${import.meta.env.BASE_URL}shelf-test/library.webp`
      bgImg.decode().then(() => addBackdrop(bgImg)).catch(() => { /* 배경 없어도 단색 배경 유지 */ })

      const v = overviewView()
      cam.pos.copy(v.pos)
      cam.tgt.copy(v.tgt)
      if (!reduced) {
        cam.pos.z += 0.55
        void goTo(v, 1.1)
      }
      rafId = requestAnimationFrame(renderFrame)
      setTimeout(() => { if (!aborted) setReady(true) }, 100)
    }

    void boot()

    return () => {
      aborted = true
      sceneApiRef.current = null
      cancelAnimationFrame(rafId)
      ro.disconnect()
      canvas.removeEventListener('webglcontextlost', onContextLost)
      canvas.removeEventListener('pointerdown', onPointerDown)
      canvas.removeEventListener('pointerup', onPointerUp)
      canvas.removeEventListener('pointermove', onPointerMove)
      window.removeEventListener('deviceorientation', onDeviceOrientation)
      window.removeEventListener('keydown', onKeyDown)

      disposeObjectTree(scene, new Set())
      woodMain.map.dispose()
      woodMain.rough.dispose()
      woodBack.map.dispose()
      woodBack.rough.dispose()
      pageTex.dispose()
      pageMat.dispose()
      aoTex.dispose()
      contactTex.dispose()
      plateGeo.dispose()
      plateEdgeMat.dispose()
      envRT.dispose()
      pmrem.dispose()
      renderer.dispose()
    }
  }, [])

  // 책 목록·부원 목록 변경 시 3D 책장만 갱신
  useEffect(() => {
    if (!ready) return
    const prev = lastSyncedRef.current
    if (prev && prev.books === books && prev.heroines === heroineByGenre) return
    lastSyncedRef.current = { books, heroines: heroineByGenre }
    sceneApiRef.current?.syncBooks(books, heroineByGenre)
  }, [books, heroineByGenre, ready])

  const selectedGenre = selectedBook ? genreForBook(selectedBook) : null
  const selectedMember = selectedGenre ? heroineByGenre[selectedGenre.code] : undefined
  const ratingStars = selectedBook?.rating ? '★'.repeat(selectedBook.rating) + '☆'.repeat(5 - selectedBook.rating) : null

  return (
    <div className="library-3d" ref={wrapRef}>
      <canvas
        ref={canvasRef}
        className="shelf-canvas"
        aria-label="동아리 서재 3D 책장. 칸을 누르면 가까이 보이고, 책을 누르면 표지와 상세 카드가 열려요."
      />

      {/* 상단 플로팅 바 */}
      <div className={`shelf-bar ${IS_DEMO ? 'is-demo' : ''}`}>
        <div className="shelf-title">
          <b>동아리 서재</b>
          <span>{loading ? '불러오는 중…' : `${books.length}권`}</span>
        </div>

        <div className="shelf-tabs" role="tablist" aria-label="서재 분류">
          <button
            role="tab"
            aria-selected={tab === 'READ'}
            className={tab === 'READ' ? 'active' : ''}
            onClick={() => onTabChange('READ')}
          >
            읽은 책
          </button>
          <button
            role="tab"
            aria-selected={tab === 'WANT_TO_READ'}
            className={tab === 'WANT_TO_READ' ? 'active' : ''}
            onClick={() => onTabChange('WANT_TO_READ')}
          >
            읽을 책
          </button>
        </div>

        <button className="shelf-rec-btn" onClick={onOpenRecommendations}>
          추천 받기
        </button>

        <button
          className={`shelf-back ${mode !== 'over' ? 'on' : ''}`}
          onClick={() => (mode === 'book' ? void sceneApiRef.current?.closeBook() : sceneApiRef.current?.goOverview())}
        >
          {mode === 'book' ? '닫기' : '전체 보기'}
        </button>
      </div>

      {/* 책이 없을 때 안내 */}
      {ready && !loading && books.length === 0 && (
        <div className="shelf-empty">
          <span>{tab === 'READ' ? '아직 꽂힌 책이 없어요.' : '읽을 책이 아직 없어요.'}</span>
          <button className="shelf-empty-btn" onClick={onEmptyAction}>
            {tab === 'READ' ? '책 등록하기' : '부원에게 추천받기'}
          </button>
        </div>
      )}

      {/* 첫 조작 전 짧은 힌트 */}
      {ready && !loading && books.length > 0 && !interacted && mode === 'over' && (
        <div className="shelf-hint">칸을 눌러 가까이 보고, 책을 눌러 상세로 들어가세요</div>
      )}

      {/* 책을 뽑았을 때 뜨는 도서 카드 */}
      <div
        className={`shelf-card ${cardVisible && selectedBook ? 'on' : ''}`}
        role="dialog"
        aria-modal="false"
        aria-hidden={!cardVisible || !selectedBook}
      >
        {selectedBook && selectedGenre && (
          <div className="shelf-paper" style={{ '--g': selectedGenre.color } as React.CSSProperties}>
            <div className="shelf-stamp">{selectedBook.status === 'READ' ? '완독' : '읽을 책'}</div>
            <h2>{selectedBook.title}</h2>
            <div className="shelf-who">{selectedBook.author}</div>
            <dl>
              <dt>칸</dt>
              <dd>
                <span className="shelf-chip">
                  <i />
                  <span>
                    {selectedBook.genreName ?? selectedGenre.name}
                    {selectedMember ? ` · ${selectedMember}` : ''}
                  </span>
                </span>
              </dd>
              {selectedBook.status === 'READ' ? (
                <>
                  <dt>기록</dt>
                  <dd>
                    {ratingStars ? `${ratingStars}` : '다 읽음'}
                    {selectedBook.readAt ? ` · ${selectedBook.readAt.slice(0, 10)}` : ''}
                  </dd>
                </>
              ) : (
                <>
                  <dt>상태</dt>
                  <dd>{selectedBook.recommendedBy ? `${selectedBook.recommendedBy} 추천` : '읽을 책 목록'}</dd>
                </>
              )}
            </dl>
            {selectedBook.review && <p className="shelf-review">“{selectedBook.review}”</p>}
            <div className="shelf-card-actions">
              <button className="shelf-card-detail" onClick={() => onOpenBook(selectedBook.id)}>
                {selectedBook.status === 'READ' ? '상세 · 독후감 보기' : '책 상세 보기'}
              </button>
              <button className="shelf-card-putback" onClick={() => void sceneApiRef.current?.closeBook()}>
                다시 꽂기
              </button>
            </div>
          </div>
        )}
      </div>

      {/* 초기 로딩 막 */}
      <div className={`shelf-load ${ready ? 'off' : ''}`}>책장 준비 중</div>
    </div>
  )
}
