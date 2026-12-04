import { useEffect, useState } from 'react'

/** Refresh views after local writes, when the tab regains focus, and while visible. */
export function useBackendRefresh(intervalMs = 20_000) {
  const [refreshKey, setRefreshKey] = useState(0)
  useEffect(() => {
    const refresh = () => setRefreshKey((current) => current + 1)
    const onVisibility = () => { if (document.visibilityState === 'visible') refresh() }
    const timer = window.setInterval(() => {
      if (document.visibilityState === 'visible') refresh()
    }, intervalMs)
    window.addEventListener('focus', refresh)
    window.addEventListener('jalsetu:data-changed', refresh)
    document.addEventListener('visibilitychange', onVisibility)
    return () => {
      window.clearInterval(timer)
      window.removeEventListener('focus', refresh)
      window.removeEventListener('jalsetu:data-changed', refresh)
      document.removeEventListener('visibilitychange', onVisibility)
    }
  }, [intervalMs])
  return refreshKey
}
