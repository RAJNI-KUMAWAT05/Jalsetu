import { useEffect, useState } from 'react'
import { api, API_BASE_URL } from '../api'

type EvidenceItem = { id: number; url: string; contentType?: string; originalFileName?: string }

export function ProtectedEvidenceStrip({ items }: { items: EvidenceItem[] }) {
  const [urls, setUrls] = useState<Record<number, string>>({})
  useEffect(() => {
    let active = true
    const created: string[] = []
    setUrls({})
    void Promise.all(items.map(async item => {
      try {
        const response = await api.get(`${API_BASE_URL}${item.url}`, { responseType: 'blob' })
        const url = URL.createObjectURL(response.data)
        created.push(url)
        if (active) setUrls(current => ({ ...current, [item.id]: url }))
      } catch { /* The tile below reports unavailable evidence without a broken image icon. */ }
    }))
    return () => { active = false; created.forEach(URL.revokeObjectURL) }
  }, [items])
  if (!items?.length) return null
  return <div className="evidence-strip">{items.map(item => <a key={item.id} href={urls[item.id]} target="_blank" rel="noreferrer" className="evidence-thumb" aria-label={item.originalFileName || 'Evidence'}>
    {urls[item.id] ? (item.contentType?.startsWith('video/') ? <video src={urls[item.id]} controls aria-label={item.originalFileName || 'Evidence video'} /> : <img src={urls[item.id]} alt={item.originalFileName || 'Evidence'} />) : <span>{item.originalFileName || 'Evidence unavailable'}</span>}
  </a>)}</div>
}
