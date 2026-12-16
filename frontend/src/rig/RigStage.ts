import { Application } from 'pixi.js'
import { RigActor } from './RigActor'

interface Entry {
  actor: RigActor
  anchor: HTMLElement
  minTop?: number
  s: number
  ox: number
  oy: number
}

/**
 * 캔버스 하나에 여러 리그를 그리는 무대.
 * 각 부원은 DOM 요소(로비의 버튼 자리 등)를 "앵커"로 갖고, 리사이즈/레이아웃 변경 시에만
 * 위치를 다시 계산해 그려짐. 높이를 앵커 높이에 맞추고 발끝(아래 가운데)을 맞춤.
 */
export class RigStage {
  private app = new Application()
  private entries = new Map<string, Entry>()
  private ready: Promise<void>
  private initialized = false
  private destroyed = false
  private paused = false
  private layoutDirty = true
  private hostRect: DOMRect | null = null
  private pointer: { x: number; y: number } | null = null
  private host: HTMLElement
  private followPointer: boolean
  private ro: ResizeObserver | null = null

  constructor(host: HTMLElement, opts: { followPointer?: boolean } = {}) {
    this.host = host
    this.followPointer = !!opts.followPointer
    if (typeof ResizeObserver !== 'undefined') {
      this.ro = new ResizeObserver(this.markLayoutDirty)
      this.ro.observe(host)
    }
    window.addEventListener('resize', this.markLayoutDirty, { passive: true })
    window.addEventListener('orientationchange', this.markLayoutDirty, { passive: true })
    host.addEventListener('animationend', this.markLayoutDirty, { passive: true })
    document.addEventListener('visibilitychange', this.onVisibility)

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
        this.initialized = true
        const c = this.app.canvas
        c.style.position = 'absolute'
        c.style.inset = '0'
        c.style.width = '100%'
        c.style.height = '100%'
        c.style.pointerEvents = 'none'
        host.appendChild(c)
        this.app.ticker.add((tk) => this.tick(tk.deltaMS))
        if (this.followPointer) window.addEventListener('pointermove', this.onPointer, { passive: true })
        this.markLayoutDirty()
        this.syncTicker()
      })
  }

  whenReady() {
    return this.ready
  }

  private markLayoutDirty = () => {
    this.layoutDirty = true
    this.hostRect = null
  }

  private onVisibility = () => {
    this.syncTicker()
  }

  private syncTicker() {
    if (!this.initialized || this.destroyed || !this.app.ticker) return
    if (this.paused || document.hidden) this.app.ticker.stop()
    else this.app.ticker.start()
  }

  private onPointer = (e: PointerEvent) => {
    const r = this.hostRect ?? (this.hostRect = this.host.getBoundingClientRect())
    if (!this.pointer) this.pointer = { x: e.clientX - r.left, y: e.clientY - r.top }
    else {
      this.pointer.x = e.clientX - r.left
      this.pointer.y = e.clientY - r.top
    }
  }

  /**
   * tint: 배경 빛에 맞추는 색 (예 0xf7e6d1 = 노을빛에 살짝 따뜻하게)
   * minTop: 머리 위 여백 (무대 높이 비율). 화면이 어떤 비율이든 머리 끝이 이 선보다 위로 안 올라감
   */
  add(key: string, actor: RigActor, anchor: HTMLElement, opts: { tint?: number; minTop?: number } = {}) {
    this.remove(key)
    if (opts.tint != null) actor.view.tint = opts.tint
    const entry: Entry = { actor, anchor, minTop: opts.minTop, s: 0, ox: 0, oy: 0 }
    this.entries.set(key, entry)
    this.ro?.observe(anchor)
    this.app.stage.addChild(actor.view)
    this.markLayoutDirty()
    this.refreshLayout()
  }

  remove(key: string) {
    const e = this.entries.get(key)
    if (!e) return
    this.entries.delete(key)
    let shared = false
    for (const other of this.entries.values()) {
      if (other.anchor === e.anchor) { shared = true; break }
    }
    if (!shared) this.ro?.unobserve(e.anchor)
    e.actor.destroy()
  }

  get(key: string) {
    return this.entries.get(key)?.actor
  }

  setPaused(paused: boolean) {
    this.paused = paused
    this.syncTicker()
  }

  private layout(e: Entry, hr: DOMRect) {
    const r = e.anchor.getBoundingClientRect()
    const b = e.actor.bounds
    if (!r.height || !b.h) {
      e.s = 0
      e.ox = 0
      e.oy = 0
      return false
    }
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
    e.s = s
    e.ox = ox
    e.oy = oy
    return true
  }

  private refreshLayout() {
    const hr = this.host.getBoundingClientRect()
    this.hostRect = hr
    let allReady = true
    for (const e of this.entries.values()) {
      if (!this.layout(e, hr)) allReady = false
    }
    this.layoutDirty = !allReady
  }

  private tick(dt: number) {
    if (this.layoutDirty) this.refreshLayout()
    for (const e of this.entries.values()) {
      if (this.pointer && e.s) {
        const [hx, hy] = e.actor.rig.headPivot
        const px = e.ox + hx * e.s
        const py = e.oy + (hy - 140) * e.s
        const reach = e.actor.bounds.h * e.s * 0.6
        e.actor.setLook((this.pointer.x - px) / reach, (py - this.pointer.y) / reach)
      }
      e.actor.update(dt)
    }
  }

  destroy() {
    this.destroyed = true
    this.ro?.disconnect()
    this.ro = null
    window.removeEventListener('pointermove', this.onPointer)
    window.removeEventListener('resize', this.markLayoutDirty)
    window.removeEventListener('orientationchange', this.markLayoutDirty)
    this.host.removeEventListener('animationend', this.markLayoutDirty)
    document.removeEventListener('visibilitychange', this.onVisibility)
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
