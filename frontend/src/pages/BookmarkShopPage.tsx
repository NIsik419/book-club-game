import { useCallback, useEffect, useRef, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { shopApi } from '../api/client'
import type { ShopItemView, ShopResponse } from '../api/types'
import { BackIcon, BookmarkIcon } from '../components/NavIcons'
import ServerWakeNotice from '../components/ServerWakeNotice'
import { IS_DEMO } from '../demo/demoMode'
import { usePlacement } from '../layout/placement'
import { useAuth } from '../lib/auth'
import { useDelayedLoading } from '../lib/useDelayedLoading'

function formatLogTime(iso: string): string {
  if (!iso) return ''
  const [date, time] = iso.split('T')
  const md = date ? date.slice(5).replace('-', '.') : ''
  const hm = time ? time.slice(0, 5) : ''
  return hm ? `${md} ${hm}` : md
}

/** 책갈피 상점 · 기록장 (로비 상단 책갈피 수에서 진입) */
export default function BookmarkShopPage() {
  const navigate = useNavigate()
  const place = usePlacement()
  const { refresh } = useAuth()
  const [data, setData] = useState<ShopResponse | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [busyId, setBusyId] = useState<string | null>(null)
  const [notice, setNotice] = useState<string | null>(null)
  const [highlightHistory, setHighlightHistory] = useState(false)
  const historyRef = useRef<HTMLElement>(null)
  const noticeTimerRef = useRef<number | null>(null)

  useEffect(() => {
    return () => {
      if (noticeTimerRef.current !== null) window.clearTimeout(noticeTimerRef.current)
    }
  }, [])

  const goBack = () => {
    const idx = (window.history.state as { idx?: number } | null)?.idx
    if (typeof idx === 'number' && idx > 0) navigate(-1)
    else navigate('/lobby', { replace: true })
  }

  const load = useCallback(async () => {
    setError(null)
    try {
      setData(await shopApi.get())
    } catch (err) {
      setError((err as Error).message || '책갈피 정보를 못 불러왔어요.')
    }
  }, [])

  useEffect(() => {
    void load()
  }, [load])

  const handleItemClick = async (item: ShopItemView) => {
    if (!item.enabled || busyId) return
    if (item.id === 'history-log') {
      setHighlightHistory(true)
      const count = data?.history.length ?? 0
      setNotice(count > 0 ? `기록장 ${count}건을 보고 있어요` : '아직 쌓인 기록이 없어요')
      historyRef.current?.scrollTo({ top: 0, behavior: 'smooth' })
      historyRef.current?.scrollIntoView({ behavior: 'smooth', block: 'nearest' })
      if (noticeTimerRef.current !== null) window.clearTimeout(noticeTimerRef.current)
      noticeTimerRef.current = window.setTimeout(() => {
        setHighlightHistory(false)
        setNotice(null)
      }, 2200)
      return
    }
    setBusyId(item.id)
    setNotice(null)
    try {
      const res = await shopApi.buy(item.id)
      setNotice(`${res.itemName} 완료! 남은 책갈피 ${res.bookmarks}개`)
      await Promise.all([load(), refresh()])
    } catch (err) {
      setNotice((err as Error).message || '지금은 사용할 수 없어요.')
    } finally {
      setBusyId(null)
    }
  }

  const showLoading = useDelayedLoading(!data && !error)

  return (
    <div className={`shop-page${IS_DEMO ? ' is-demo' : ''}`}>
      <header className="shop-header" {...place('shop.header')}>
        <div className="shop-header-top">
          <button type="button" className="icon-btn back-btn shop-back" onClick={goBack} aria-label="뒤로 가기">
            <BackIcon />
          </button>
          <h1>책갈피</h1>
          <div className="shop-count-pill" aria-label={`보유 책갈피 ${data?.bookmarks ?? 0}개`}>
            <BookmarkIcon />
            <b>{data ? data.bookmarks : '…'}</b>
            <span>개</span>
          </div>
        </div>
        <p className="shop-explain">이번 주에 호감도가 가득 차면 넘친 만큼 책갈피로 모여요</p>
      </header>

      <section className="shop-panel" {...place('shop.items')} aria-label="책갈피 교환 목록">
        <div className="shop-panel-head">
          <h2>어디에 쓸 수 있나요?</h2>
          {notice && <span className="shop-notice">{notice}</span>}
        </div>
        {error && (
          <div className="shop-error">
            <p className="error">{error}</p>
            <button onClick={() => void load()}>다시 불러오기</button>
          </div>
        )}
        {!data && !error && showLoading && (
          <>
            <p className="muted center-text">불러오는 중…</p>
            <ServerWakeNotice active compact />
          </>
        )}
        {data && (
          <ul className="shop-item-list">
            {data.items.map((item) => {
              const disabled = !item.enabled
              const affordable = data.bookmarks >= item.price
              return (
                <li key={item.id} className={`shop-item${disabled ? ' is-disabled' : ''}`}>
                  <div className="shop-item-info">
                    <div className="shop-item-title">
                      <strong>{item.name}</strong>
                      {disabled && <span className="shop-badge-soon">준비 중</span>}
                      {!disabled && item.price === 0 && <span className="shop-badge-open">무료</span>}
                    </div>
                    <p>{item.description}</p>
                  </div>
                  <div className="shop-item-act">
                    {disabled ? (
                      <span className="shop-price-tag">
                        <BookmarkIcon /> {item.price}
                      </span>
                    ) : (
                      <button
                        className="shop-buy-btn"
                        disabled={busyId === item.id || !affordable}
                        onClick={() => void handleItemClick(item)}
                      >
                        {item.price === 0 ? '보기' : `${item.price}개 쓰기`}
                      </button>
                    )}
                  </div>
                </li>
              )
            })}
          </ul>
        )}
      </section>

      <section
        ref={historyRef}
        className={`shop-panel shop-history-panel${highlightHistory ? ' is-highlight' : ''}`}
        {...place('shop.history')}
        aria-label="책갈피 기록장"
      >
        <div className="shop-panel-head">
          <h2>책갈피 기록장</h2>
          <span className="muted">{data ? `${data.history.length}건` : ''}</span>
        </div>
        {!data && !error && showLoading && <p className="muted center-text">불러오는 중…</p>}
        {data && data.history.length === 0 && (
          <p className="muted shop-empty">아직 책갈피 기록이 없어요. 호감도가 넘치면 여기에 차곡차곡 쌓여요.</p>
        )}
        {data && data.history.length > 0 && (
          <ul className="shop-history-list">
            {data.history.map((log) => (
              <li key={log.id} className="shop-history-row">
                <span className={`shop-delta ${log.amount >= 0 ? 'plus' : 'minus'}`}>
                  {log.amount >= 0 ? `+${log.amount}` : log.amount}
                </span>
                <span className="shop-reason">{log.reason}</span>
                <time className="shop-time">{formatLogTime(log.createdAt)}</time>
              </li>
            ))}
          </ul>
        )}
      </section>
    </div>
  )
}
