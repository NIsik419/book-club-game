/// <reference types="vite/client" />

interface ImportMetaEnv {
  /** 백엔드 주소 (예: https://xxxx.trycloudflare.com). 비우면 같은 사이트의 /api */
  readonly VITE_API_BASE?: string
}
