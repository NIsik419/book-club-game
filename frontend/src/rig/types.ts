/**
 * 라이브 리그 데이터 (tools/rig/export_rig.py 가 만드는 rig.json).
 * 좌표는 전부 원본 스탠딩 캔버스 픽셀 기준.
 */
export type Drive =
  | 'body' | 'head' | 'face' | 'brow'
  | 'eyeOpen' | 'eyeClosed' | 'iris'
  | 'mouthOpen' | 'mouthClosed' | 'mouthShape'
  | 'hairBack' | 'hairSide' | 'bangs' | 'arm'

export interface RigPart {
  id: string
  file: string
  x: number
  y: number
  w: number
  h: number
  drive: Drive
  /** 머리카락이 흔들릴 때 매달린 점 */
  root?: [number, number]
  /** 이 파트 안쪽만 보이게 자르는 파트 id (홍채 → 흰자) */
  clip?: string
  /** 이 포즈일 때만 보임 */
  pose?: string
  /** mouthShape: 어떤 입 모양인지 (talk / o / i) */
  shape?: string
}

export interface RigData {
  version: number
  canvas: [number, number]
  headPivot: [number, number]
  shoulderR: [number, number]
  eyeR: [number, number]
  eyeL: [number, number]
  mouth: [number, number]
  poses: string[]
  /** 탭해서 크게 볼 때: 파트 전부 */
  full: RigPart[]
  /** 로비용: 합친 레이어 몇 장, 숨쉬기와 눈 깜빡임만 */
  lite: RigPart[]
}

export type RigMode = 'full' | 'lite'
