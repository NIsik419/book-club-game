import { Application } from 'pixi.js'
import { RigActor } from './RigActor'

interface Entry {
  actor: RigActor
  anchor: HTMLElement
  minTop?: number
}

/**
 * 캔버스 하나에 여러 리그를 그리는 무대.
 * 각 부원은 DOM 요소(로비의 버튼 자리 등)를 "앵커"로 갖고, 매 프레임 그 자리에 맞춰 그려짐.
 * 높이를 앵커 높이에 맞추고 발끝(아래 가운데)을 맞춤.
 */
export class RigStage {
  private app = new Application()
  private entries = new Map<string, Entry>()
  private ready: Promise<void>
  private destroyed = false
  private pointer: { x: number; y: number } | null = null
  private host: HTMLElement
  private followPointer: boolean

  constructor(host: HTMLElement, opts: { followPointer?: boolean } = {}) {
    this.host = host
    this.followPointer = !!opts.followPointer
    this.ready = this.app
      .init({
        resizeTo: host,
        backgroundAlpha: 0,
        antialias: true,
        autoDensity: true,
        resolution: Math.min(window.devicePixelRatio || 1, 2),
        preference: 'webgl',
      })
      .then(() => {
        if (this.destroyed) {
          this.app.destroy(true)
          return
        }
        const c = this.app.canvas
        c.style.position = 'absolute'
        c.style.inset = '0'
        c.style.width = '100%'
        c.style.height = '100%'
        c.style.pointerEvents = 'none'
        host.appendChild(c)
        this.app.ticker.add((tk) => this.tick(tk.deltaMS))
        if (this.followPointer) window.addEventListener('pointermove', this.onPointer, { passive: true })
      })
  }

  whenReady() {
    return this.ready
  }

  private onPointer = (e: PointerEvent) => {
    const r = this.host.getBoundingClientRect()
    this.pointer = { x: e.clientX - r.left, y: e.clientY - r.top }
  }

  /**
   * tint: 배경 빛에 맞추는 색 (예 0xf7e6d1 = 노을빛에 살짝 따뜻하게)
   * minTop: 머리 위 여백 (무대 높이 비율). 화면이 어떤 비율이든 머리 끝이 이 선보다 위로 안 올라감
   */
  add(key: string, actor: RigActor, anchor: HTMLElement, opts: { tint?: number; minTop?: number } = {}) {
    this.remove(key)
    if (opts.tint != null) actor.view.tint = opts.tint
    this.entries.set(key, { actor, anchor, minTop: opts.minTop })
    this.app.stage.addChild(actor.view)
    this.layout(this.entries.get(key)!)
  }

  remove(key: string) {
    const e = this.entries.get(key)
    if (!e) return
    this.entries.delete(key)
    e.actor.destroy()
  }

  get(key: string) {
    return this.entries.get(key)?.actor
  }

  setPaused(paused: boolean) {
    if (!this.app.ticker) return
    if (paused) this.app.ticker.stop()
    else this.app.ticker.start()
  }

  private layout(e: Entry) {
    const hr = this.host.getBoundingClientRect()
    const r = e.anchor.getBoundingClientRect()
    const b = e.actor.bounds
    if (!r.height || !b.h) return { s: 0, ox: 0, oy: 0 }
    const s = r.height / b.h
    const ox = r.left - hr.left + r.width / 2 - (b.x + b.w / 2) * s
    let oy = r.bottom - hr.top - (b.y + b.h) * s
    if (e.minTop != null) {
      // 머리카락 흔들림·숨쉬기로 조금 더 올라가는 만큼 여유를 더 둠
      const top = Math.max(e.minTop * hr.height, 14) + b.h * s * 0.015
      if (oy + b.y * s < top) oy = top - b.y * s
    }
    e.actor.view.scale.set(s)
    e.actor.view.position.set(ox, oy)
    return { s, ox, oy }
  }

  private tick(dt: number) {
    for (const e of this.entries.values()) {
      const { s, ox, oy } = this.layout(e)
      if (this.pointer && s) {
        const [hx, hy] = e.actor.rig.headPivot
        const px = ox + hx * s
        const py = oy + (hy - 140) * s
        const reach = e.actor.bounds.h * s * 0.6
        e.actor.setLook((this.pointer.x - px) / reach, (py - this.pointer.y) / reach)
      }
      e.actor.update(dt)
    }
  }

  destroy() {
    this.destroyed = true
    window.removeEventListener('pointermove', this.onPointer)
    for (const k of [...this.entries.keys()]) this.remove(k)
    this.ready.then(() => {
      try {
        this.app.destroy(true, { children: true })
      } catch {
        /* 이미 정리됨 */
      }
    })
  }
}
