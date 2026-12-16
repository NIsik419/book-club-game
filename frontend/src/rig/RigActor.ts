import { Container, Matrix, Sprite, Texture } from 'pixi.js'
import type { RigData, RigMode, RigPart } from './types'

/**
 * 우리 자체 2.5D 리그 렌더러 (PixiJS). 파트마다 "어떻게 움직이는지(drive)"만 보고
 * 매 프레임 변환 행렬을 계산해서 스프라이트에 넣는다. 메시 변형은 없음.
 *
 * - lite: 숨쉬기, 눈 깜빡임, 고개 살짝 (로비에서 여러 명 동시에)
 * - full: 위 + 시선/고개 따라오기, 눈동자, 머리카락 흔들림, 팔 흔들림, 말할 때 입, 포즈 바꾸기
 */

type M = [number, number, number, number, number, number] // a b c d tx ty

const I: M = [1, 0, 0, 1, 0, 0]
const mul = (A: M, B: M): M => [
  A[0] * B[0] + A[2] * B[1], A[1] * B[0] + A[3] * B[1],
  A[0] * B[2] + A[2] * B[3], A[1] * B[2] + A[3] * B[3],
  A[0] * B[4] + A[2] * B[5] + A[4], A[1] * B[4] + A[3] * B[5] + A[5],
]
const tr = (x: number, y: number): M => [1, 0, 0, 1, x, y]

const mulTo = (out: M, A: M, B: M): M => {
  const a0 = A[0], a1 = A[1], a2 = A[2], a3 = A[3], a4 = A[4], a5 = A[5]
  const b0 = B[0], b1 = B[1], b2 = B[2], b3 = B[3], b4 = B[4], b5 = B[5]
  out[0] = a0 * b0 + a2 * b1
  out[1] = a1 * b0 + a3 * b1
  out[2] = a0 * b2 + a2 * b3
  out[3] = a1 * b2 + a3 * b3
  out[4] = a0 * b4 + a2 * b5 + a4
  out[5] = a1 * b4 + a3 * b5 + a5
  return out
}
const trTo = (out: M, x: number, y: number): M => {
  out[0] = 1; out[1] = 0; out[2] = 0; out[3] = 1; out[4] = x; out[5] = y
  return out
}
const rotAboutTo = (out: M, a: number, px: number, py: number): M => {
  const c = Math.cos(a), s = Math.sin(a)
  out[0] = c; out[1] = s; out[2] = -s; out[3] = c
  out[4] = px - c * px + s * py
  out[5] = py - s * px - c * py
  return out
}
const scaleAboutTo = (out: M, sx: number, sy: number, px: number, py: number): M => {
  out[0] = sx; out[1] = 0; out[2] = 0; out[3] = sy
  out[4] = px - sx * px; out[5] = py - sy * py
  return out
}

const clamp = (v: number, lo: number, hi: number) => Math.max(lo, Math.min(hi, v))

/** 감쇠 스프링 하나 (머리카락, 팔) */
class Spring {
  v = 0
  x = 0
  constructor(private k: number, private c: number, private limit = 0.04) {}
  step(target: number, dt: number) {
    const a = -this.k * (this.x - target) - this.c * this.v
    this.v += a * dt
    this.x += this.v * dt
    if (this.x > this.limit || this.x < -this.limit) {
      this.x = clamp(this.x, -this.limit, this.limit)
      this.v *= 0.25
    }
    return this.x
  }
}

interface Item {
  part: RigPart
  sprite: Sprite
  local: M
  final: M
  mask?: Sprite
}

const smooth = (a: number, b: number, x: number) => {
  const k = Math.min(1, Math.max(0, (x - a) / (b - a)))
  return k * k * (3 - 2 * k)
}

const reduceMotion = typeof window !== 'undefined' && window.matchMedia?.('(prefers-reduced-motion: reduce)').matches

export class RigActor {
  readonly view = new Container()
  readonly rig: RigData
  readonly mode: RigMode
  private items: Item[] = []
  private maskedItems: { mask: Sprite; clip: Item }[] = []
  private scratchMatrix = new Matrix()
  private mBody: M = [1, 0, 0, 1, 0, 0]
  private mHead: M = [1, 0, 0, 1, 0, 0]
  private mFace: M = [1, 0, 0, 1, 0, 0]
  private mTmp1: M = [1, 0, 0, 1, 0, 0]
  private mTmp2: M = [1, 0, 0, 1, 0, 0]
  private mPart: M = [1, 0, 0, 1, 0, 0]
  private t = Math.random() * 10
  private look = { x: 0, y: 0 }
  private lookTarget = { x: 0, y: 0 }
  private prevHeadRot = 0
  private hairSide = new Spring(60, 8, 0.024)
  private bangs = new Spring(80, 10, 0.012)
  private hairBack = new Spring(45, 8, 0.012)
  private arm = new Spring(30, 7, 0.018)
  private nextBlink = 1.5 + Math.random() * 3
  private blinkT = -1
  private doubleBlink = false
  private talking = false
  private mouth = 0
  /** 지금 보이는 입 모양 (null 이면 다문 입) */
  private shape: string | null = null
  private shapeExplicit = false
  private nextShapeAt = 0
  private shapeAlpha = new Map<string, number>()
  private shapes: string[] = []
  private pose: string
  /** 이 리그의 그림이 실제로 있는 영역 (캔버스 좌표). 자리에 맞출 때 씀 */
  readonly bounds: { x: number; y: number; w: number; h: number }

  constructor(rig: RigData, textures: Map<string, Texture>, mode: RigMode) {
    this.rig = rig
    this.mode = mode
    this.pose = rig.poses[0] ?? ''
    const parts = mode === 'full' ? rig.full : rig.lite
    const byId = new Map<string, Item>()
    let x0 = Infinity, y0 = Infinity, x1 = -Infinity, y1 = -Infinity
    for (const part of parts) {
      const tex = textures.get(part.id)
      if (!tex) continue
      const sprite = new Sprite(tex)
      const local = mul(tr(part.x, part.y), [part.w / tex.width, 0, 0, part.h / tex.height, 0, 0])
      const item: Item = { part, sprite, local, final: [1, 0, 0, 1, 0, 0] }
      this.items.push(item)
      byId.set(part.id, item)
      this.view.addChild(sprite)
      if (!part.pose || part.pose === this.pose) {
        x0 = Math.min(x0, part.x); y0 = Math.min(y0, part.y)
        x1 = Math.max(x1, part.x + part.w); y1 = Math.max(y1, part.y + part.h)
      }
    }
    this.bounds = { x: x0, y: y0, w: x1 - x0, h: y1 - y0 }
    this.shapes = this.items.filter((i) => i.part.drive === 'mouthShape' && i.part.shape).map((i) => i.part.shape!)
    // 잘라서 보이는 파트 (홍채는 흰자 안쪽만, 이는 입 안쪽만)
    for (const item of this.items) {
      const clipId = item.part.clip
      const clip = clipId ? byId.get(clipId) : undefined
      if (!clip) continue
      const mask = new Sprite(clip.sprite.texture)
      this.view.addChild(mask)
      item.sprite.mask = mask
      item.mask = mask
      this.maskedItems.push({ mask, clip })
    }
    this.update(0)
  }

  /** -1..1, 오른쪽/위가 + */
  setLook(x: number, y: number) {
    this.lookTarget.x = Math.max(-1, Math.min(1, x))
    this.lookTarget.y = Math.max(-1, Math.min(1, y))
  }

  setTalking(on: boolean) {
    this.talking = on
    if (!on) {
      this.shape = null
      this.shapeExplicit = false
    }
  }

  /** 입 모양을 직접 정함 (talk / o / i, null 이면 다문 입). undefined 면 다시 뻐끔으로 돌아감 */
  setMouthShape(shape: string | null | undefined) {
    if (shape === undefined) {
      this.shapeExplicit = false
      return
    }
    this.shapeExplicit = true
    this.shape = shape && this.shapes.includes(shape) ? shape : null
  }

  setPose(pose: string) {
    if (this.rig.poses.includes(pose)) this.pose = pose
  }

  getPose() {
    return this.pose
  }

  /** 눈 깜빡임 정도 1(뜸) → 0(감음) */
  private blink(dt: number) {
    if (this.blinkT < 0) {
      this.nextBlink -= dt
      if (this.nextBlink <= 0) {
        this.blinkT = 0
        this.doubleBlink = Math.random() < 0.2
      }
      return 1
    }
    this.blinkT += dt
    const d = 0.16
    if (this.blinkT >= d) {
      if (this.doubleBlink) {
        this.doubleBlink = false
        this.blinkT = -0.08
        return 1
      }
      this.blinkT = -1
      this.nextBlink = 2.2 + Math.random() * 3.8
      return 1
    }
    return Math.abs(this.blinkT / d - 0.5) * 2
  }

  update(dtMs: number) {
    const dt = Math.min(0.05, dtMs / 1000)
    this.t += dt
    const t = this.t
    const full = this.mode === 'full'
    const amp = reduceMotion ? 0.35 : 1
    const [W, H] = this.rig.canvas
    const [hx, hy] = this.rig.headPivot

    // 시선은 부드럽게 따라옴
    const ease = 1 - Math.pow(0.001, dt)
    this.look.x += (this.lookTarget.x - this.look.x) * ease * 0.6
    this.look.y += (this.lookTarget.y - this.look.y) * ease * 0.6
    const lx = full ? this.look.x : 0
    const ly = full ? this.look.y : 0

    // 숨쉬기: 발밑 기준으로 아주 살짝 늘었다 줄었다
    const br = Math.sin((t * Math.PI * 2) / 3.8)
    rotAboutTo(this.mTmp1, 0.004 * amp * Math.sin(t * 0.9), W / 2, H)
    scaleAboutTo(this.mTmp2, 1 + 0.003 * br * amp, 1 + 0.008 * br * amp, W / 2, H)
    const body = mulTo(this.mBody, this.mTmp1, this.mTmp2)

    // 고개: 목 피벗(hx, hy)에 단단히 고정해 턱·목·손이 떨어지지 않게
    const idle = 0.008 * amp * Math.sin(t * 0.7) + 0.004 * amp * Math.sin(t * 1.9)
    const headRot = idle + lx * 0.022 * amp
    const headVel = dt > 0 ? clamp((headRot - this.prevHeadRot) / dt, -0.45, 0.45) : 0
    this.prevHeadRot = headRot
    const headTx = full ? lx * 1.5 * amp : 0
    const headTy = full ? -ly * 1.0 * amp : 0
    trTo(this.mTmp1, headTx, headTy)
    rotAboutTo(this.mTmp2, headRot, hx, hy)
    mulTo(this.mTmp1, this.mTmp1, this.mTmp2)
    const head = mulTo(this.mHead, body, this.mTmp1)
    // 눈·코·입은 얼굴 바탕 안에서만 아주 살짝 시선 따라감 (경계 분리 방지)
    const face = full ? mulTo(this.mFace, head, trTo(this.mTmp1, lx * 2.2 * amp, -ly * 1.4 * amp)) : head
    const wind = 0.006 * amp * Math.sin(t * 1.3) + 0.003 * amp * Math.sin(t * 2.7 + 1)
    const side = this.hairSide.step(-headVel * 0.2 + wind, dt)
    const bang = this.bangs.step(-headVel * 0.1 + wind * 0.4, dt)
    const back = this.hairBack.step(-headVel * 0.12 + wind * 0.4, dt)
    const armA = this.arm.step(0.006 * amp * Math.sin(t * 1.1) + 0.004 * br * amp - headVel * 0.03, dt)

    const open = this.blink(dt)
    const eyesOpen = open > 0.35
    // 말할 때 입 (예전 방식: 벌린 입 하나를 늘였다 줄였다)
    const talkTarget = this.talking ? 0.3 + 0.6 * Math.abs(Math.sin(t * 8.5)) * (0.65 + 0.35 * Math.sin(t * 2.3)) : 0
    this.mouth += (talkTarget - this.mouth) * Math.min(1, dt * 14)
    const openA = smooth(0.12, 0.2, this.mouth)
    // 입 모양 그림이 있으면: 뻐끔 (작게 벌린 입 ↔ 다문 입을 천천히 번갈아), 따로 받은 모양이 있으면 그걸 씀
    if (this.shapes.length && this.talking && !this.shapeExplicit && t >= this.nextShapeAt) {
      const opening = this.shape === null
      this.shape = opening ? (this.shapes.includes('talk') ? 'talk' : this.shapes[0]) : null
      this.nextShapeAt = t + (opening ? 0.26 + Math.random() * 0.08 : 0.2 + Math.random() * 0.08)
    }
    let closedA = 1
    for (const sh of this.shapes) {
      const cur = this.shapeAlpha.get(sh) ?? 0
      const v = cur + ((this.shape === sh ? 1 : 0) - cur) * Math.min(1, dt * 16)
      this.shapeAlpha.set(sh, v)
      closedA -= v
    }
    closedA = Math.max(0, closedA)
    const [mx, my] = this.rig.mouth
    const [sx, sy] = this.rig.shoulderR

    for (const it of this.items) {
      const p = it.part
      let m: M = I
      let visible = !p.pose || p.pose === this.pose
      switch (p.drive) {
        case 'body': m = body; break
        case 'head': m = head; break
        case 'face': m = face; break
        case 'brow': m = full ? mulTo(this.mPart, face, trTo(this.mTmp1, 0, -ly * 1.2 * amp)) : face; break
        case 'eyeOpen': m = face; visible &&= eyesOpen; break
        case 'eyeClosed': m = face; visible &&= !eyesOpen; break
        case 'iris': m = mulTo(this.mPart, face, trTo(this.mTmp1, lx * 6.5 * amp, -ly * 4.5 * amp)); visible &&= eyesOpen; break
        case 'mouthClosed': {
          m = face
          const a = this.shapes.length ? closedA : 1 - openA
          visible &&= a > 0.01
          it.sprite.alpha = a
          break
        }
        case 'mouthShape': {
          m = face
          const a = this.shapeAlpha.get(p.shape ?? '') ?? 0
          visible &&= a > 0.01
          it.sprite.alpha = a
          break
        }
        case 'mouthOpen':
          // 윗입술 선을 기준으로 아래로 벌어짐
          m = mulTo(this.mPart, face, scaleAboutTo(this.mTmp1, 0.78 + 0.17 * this.mouth, 0.22 + 0.5 * this.mouth, mx, my - 24))
          visible &&= openA > 0.01
          it.sprite.alpha = openA
          break
        case 'hairBack':
          // 로비 lite 모드에서는 정수리 외곽선이 front 와 갈라지지 않게 head 에 고정
          m = full ? mulTo(this.mPart, head, rotAboutTo(this.mTmp1, back * 0.3, hx, p.y + 40)) : head
          break
        case 'hairSide': {
          const rx = p.root ? p.root[0] : p.x + p.w / 2
          const ry = p.root ? p.root[1] : p.y
          m = mulTo(this.mPart, head, rotAboutTo(this.mTmp1, side * 0.65, rx, ry))
          break
        }
        case 'bangs': {
          const rx = p.root ? p.root[0] : p.x + p.w / 2
          const ry = p.root ? p.root[1] : p.y
          m = mulTo(this.mPart, head, rotAboutTo(this.mTmp1, bang * 0.35, rx, ry))
          break
        }
        case 'arm':
          // 턱 괸 손이 턱에서 떨어지지 않게 고개 이동과 같이 따라감
          trTo(this.mTmp1, headTx, headTy)
          rotAboutTo(this.mTmp2, armA, sx, sy)
          mulTo(this.mTmp1, this.mTmp1, this.mTmp2)
          m = mulTo(this.mPart, body, this.mTmp1)
          break
      }
      it.sprite.visible = visible
      const f = mulTo(it.final, m, it.local)
      this.scratchMatrix.set(f[0], f[1], f[2], f[3], f[4], f[5])
      it.sprite.setFromMatrix(this.scratchMatrix)
    }
    for (const { mask, clip } of this.maskedItems) {
      const c = clip.final
      this.scratchMatrix.set(c[0], c[1], c[2], c[3], c[4], c[5])
      mask.setFromMatrix(this.scratchMatrix)
    }
  }

  destroy() {
    this.view.destroy({ children: true })
  }
}
