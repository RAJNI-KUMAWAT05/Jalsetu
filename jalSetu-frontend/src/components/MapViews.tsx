import { useCallback, useEffect, useMemo, useRef, useState } from 'react'
import { Link } from 'react-router-dom'
import { CircleMarker, MapContainer, Marker, Popup, TileLayer, useMap, useMapEvents } from 'react-leaflet'
import { apiErrorMessage, gisApi } from '../api'
import type { LeafletMouseEvent } from 'leaflet'
import L from 'leaflet'
import { useBackendRefresh } from '../api/useBackendRefresh'
import { reverseGeocode } from '../api/geocoding'

function BoundsReporter({ onChange }: { onChange: (bounds: any) => void }) {
  const map = useMap()
  useMapEvents({ moveend: () => onChange(map.getBounds()) })
  useEffect(() => { onChange(map.getBounds()) }, [map, onChange])
  return null
}

function formatEnum(value: string) {
  return value.replaceAll('_', ' ').toLowerCase().replace(/^\w/, (c) => c.toUpperCase())
}

function MapResizeSync() {
  const map = useMap()
  useEffect(() => {
    const invalidate = () => map.invalidateSize({ pan: false })
    const frame = requestAnimationFrame(invalidate)
    const observer = typeof ResizeObserver !== 'undefined' ? new ResizeObserver(invalidate) : null
    observer?.observe(map.getContainer())
    window.addEventListener('resize', invalidate)
    return () => { cancelAnimationFrame(frame); observer?.disconnect(); window.removeEventListener('resize', invalidate) }
  }, [map])
  return null
}

const selectedLocationIcon = L.divIcon({ className: 'jalsetu-location-marker', html: '<span></span>', iconSize: [24, 24], iconAnchor: [12, 12] })

function PickerMapSync({ latitude, longitude }: { latitude: number | null; longitude: number | null }) {
  const map = useMap()
  useEffect(() => {
    if (latitude !== null && longitude !== null) map.setView([latitude, longitude], Math.max(map.getZoom(), 14), { animate: true })
  }, [latitude, longitude, map])
  return null
}

function NearbyReports({ latitude, longitude, radiusKm }: { latitude: number | null; longitude: number | null; radiusKm: number }) {
  const [features, setFeatures] = useState<any[]>([])
  const [riskAreas, setRiskAreas] = useState<any[]>([])
  const [loading, setLoading] = useState(false)
  const [error, setError] = useState('')
  const [hasMore, setHasMore] = useState(false)
  const [page, setPage] = useState(0)
  const requestId = useRef(0)
  const load = useCallback(async (requestedPage = 0, append = false) => {
    if (latitude === null || longitude === null) { setFeatures([]); setRiskAreas([]); return }
    const id = ++requestId.current
    setLoading(true); setError('')
    if (!append) { setFeatures([]); setPage(0) }
    try {
      const response = await gisApi.nearby(latitude, longitude, radiusKm, requestedPage)
      if (id !== requestId.current) return
      const data = response.data?.data
      const rows = Array.isArray(data?.features) ? data.features : []
      setFeatures((current) => [...new Map([...(append ? current : []), ...rows]
        .filter((row: any) => row?.properties?.id != null)
        .map((row: any) => [row.properties.id, row])).values()])
      setRiskAreas(Array.isArray(data?.riskAreas) ? data.riskAreas : [])
      setHasMore(Boolean(data?.hasMore))
      setPage(requestedPage)
    } catch (err) { if (id === requestId.current) setError(apiErrorMessage(err, 'Nearby reports could not be loaded.')) }
    finally { if (id === requestId.current) setLoading(false) }
  }, [latitude, longitude, radiusKm])
  useEffect(() => { void load(0, false); return () => { requestId.current++ } }, [load])
  const color = (p: any) => ['RESOLVED', 'REJECTED'].includes(String(p.status).toUpperCase()) ? '#75838a'
    : p.severity === 'CRITICAL' ? '#bf3f40' : p.severity === 'HIGH' ? '#dd7144' : '#3486a8'
  return <>
    {features.map((row: any) => {
      const p = row.properties || {}; const coords = row.geometry?.coordinates || []
      if (coords.length < 2) return null
      const markerColor = color(p)
      return <CircleMarker key={`nearby-${p.id}`} center={[Number(coords[1]), Number(coords[0])]} radius={8}
        pathOptions={{ color: '#fff', fillColor: markerColor, fillOpacity: 0.95, weight: 2 }}>
        <Popup><strong>{p.visibility === 'PUBLIC_INCIDENT' ? 'Public reported incident' : p.visibility === 'OWN_REPORT' ? 'Your report' : p.visibility === 'ASSIGNED_REPORT' ? 'Assigned report' : 'Authority report'}</strong><br />{p.reportCode}<br />{formatEnum(p.category)} · {formatEnum(p.severity)}<br />{formatEnum(p.status)} · {p.distanceKm} km<br />Reported {new Date(p.createdAt).toLocaleString('en-IN')}</Popup>
      </CircleMarker>
    })}
    {riskAreas.map((row: any) => {
      const p = row.properties || {}; const coords = row.geometry?.coordinates || []
      if (coords.length < 2) return null
      return <CircleMarker key={`risk-${p.id}`} center={[Number(coords[1]), Number(coords[0])]} radius={11}
        pathOptions={{ color: '#5d477c', fillColor: '#9b83bd', fillOpacity: 0.52, weight: 2, dashArray: '4 4' }}>
        <Popup><strong>Calculated risk area</strong><br />Rules based prioritization<br />{formatEnum(p.riskCategory)} risk · score {Number(p.priorityScore).toFixed(1)}<br />Based on {p.reportCount} report(s) · {p.distanceKm} km<br />Calculated {new Date(p.calculatedAt).toLocaleString('en-IN')}</Popup>
      </CircleMarker>
    })}
    <div className="nearby-map-status" aria-live="polite">
      {loading ? 'Loading nearby map layers…' : error ? <span role="alert">{error}</span>
        : latitude === null ? 'Choose a point to check nearby incidents.' : `${features.length} reported incident(s) · ${riskAreas.length} calculated risk area(s) within ${radiusKm} km`}
      <button type="button" onClick={() => void load(0, false)} disabled={latitude === null || loading}>{error ? 'Retry' : 'Refresh'}</button>
      {hasMore && <button type="button" onClick={() => void load(page + 1, true)} disabled={loading}>Load more incidents</button>}
    </div>
  </>
}

export function LocationPicker({ latitude, longitude, onSelect, onConfirm, onCurrentLocation, radiusKm = 3, onRadiusChange, nearby = true }: {
  latitude: number | null
  longitude: number | null
  onSelect: (latitude: number, longitude: number) => void
  onConfirm?: (latitude: number, longitude: number) => void
  onCurrentLocation?: (latitude: number, longitude: number, address: string) => void
  radiusKm?: number
  onRadiusChange?: (radiusKm: number) => void
  nearby?: boolean
}) {
  const [geoError, setGeoError] = useState('')
  const [geolocating, setGeolocating] = useState(false)
  const [confirmed, setConfirmed] = useState(false)
  const selectionVersion = useRef(0)
  const mounted = useRef(true)
  useEffect(() => {
    mounted.current = true
    return () => { mounted.current = false; selectionVersion.current += 1 }
  }, [])
  const select = useCallback((lat: number, lng: number) => {
    selectionVersion.current += 1
    setConfirmed(false)
    onSelect(Number(lat.toFixed(6)), Number(lng.toFixed(6)))
  }, [onSelect])
  const useCurrentLocation = () => {
    setGeoError('')
    if (!navigator.geolocation) { setGeoError('Location is not available in this browser. Select a point on the map.'); return }
    setGeolocating(true)
    navigator.geolocation.getCurrentPosition((position) => {
      if (!mounted.current) return
      const lat = Number(position.coords.latitude.toFixed(6))
      const lng = Number(position.coords.longitude.toFixed(6))
      select(lat, lng)
      const requestVersion = selectionVersion.current
      if (onCurrentLocation) {
        void reverseGeocode(lat, lng).then((address) => {
          if (!mounted.current || requestVersion !== selectionVersion.current) return
          onCurrentLocation(lat, lng, address)
          setGeoError('')
        }).catch(() => {
          if (mounted.current && requestVersion === selectionVersion.current) setGeoError('Your coordinates were detected, but a readable address could not be resolved. Enter the location manually.')
        }).finally(() => { if (mounted.current && requestVersion === selectionVersion.current) setGeolocating(false) })
      } else setGeolocating(false)
    }, (error) => {
      if (!mounted.current) return
      setGeoError(error.code === error.PERMISSION_DENIED ? 'Location permission was denied. Select a point on the map or allow location access.'
        : error.code === error.TIMEOUT ? 'Location took too long. Try again or select a point on the map.' : 'Current location is unavailable. Select a point on the map.')
      setGeolocating(false)
    }, { enableHighAccuracy: true, timeout: 12_000, maximumAge: 30_000 })
  }
  function ClickHandler() {
    useMapEvents({ click: (event: LeafletMouseEvent) => select(event.latlng.lat, event.latlng.lng) })
    return null
  }
  return <div className="location-picker">
    <div className="location-picker-controls"><button type="button" className="button-secondary" onClick={useCurrentLocation} disabled={geolocating}>{geolocating ? 'Getting location…' : '📍 Use My Current Location'}</button>
      {nearby && <label>Nearby radius<select value={radiusKm} onChange={(e) => onRadiusChange?.(Number(e.target.value))}><option value={1}>1 km</option><option value={3}>3 km</option><option value={5}>5 km</option></select></label>}
    </div>
    {geoError && <div className="form-error" role="alert">{geoError}</div>}
    <div className="map-frame" style={{ height: 270, marginTop: 8 }}>
    <MapContainer center={latitude !== null && longitude !== null ? [latitude, longitude] : [23.247, 77.397]} zoom={12} scrollWheelZoom style={{ height: '100%', width: '100%' }}>
      <MapResizeSync />
      <PickerMapSync latitude={latitude} longitude={longitude} />
      <TileLayer attribution='&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a>' url="https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png" />
      <ClickHandler />
      {nearby && <NearbyReports latitude={latitude} longitude={longitude} radiusKm={radiusKm} />}
      {latitude !== null && longitude !== null && <Marker icon={selectedLocationIcon} position={[latitude, longitude]} draggable eventHandlers={{ dragend: (event) => {
        const point = event.target.getLatLng(); select(point.lat, point.lng)
      } }}><Popup>Selected location · {latitude.toFixed(6)}, {longitude.toFixed(6)}</Popup></Marker>}
    </MapContainer>
    </div>
    <div className="location-picker-footer"><span>{latitude !== null && longitude !== null ? `Selected coordinates: ${latitude.toFixed(6)}, ${longitude.toFixed(6)}` : 'Select a point on the map or use GPS.'}</span>
      {latitude !== null && longitude !== null && <button type="button" className="button-primary" onClick={() => { setConfirmed(true); onConfirm?.(latitude, longitude) }}>{confirmed ? 'Location confirmed' : 'Confirm this location'}</button>}
    </div>
  </div>
}

export function LocationPreview({ latitude, longitude }: { latitude: number; longitude: number }) {
  return <div className="report-location-preview" aria-label={`Map showing report at ${latitude}, ${longitude}`}>
    <MapContainer center={[latitude, longitude]} zoom={15} scrollWheelZoom={false} dragging={false} zoomControl={false} style={{ height: '100%', width: '100%' }}>
      <MapResizeSync />
      <TileLayer attribution='&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a>' url="https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png" />
      <Marker icon={selectedLocationIcon} position={[latitude, longitude]}><Popup>Reported location · {latitude.toFixed(6)}, {longitude.toFixed(6)}</Popup></Marker>
    </MapContainer>
  </div>
}

export function MiniMap({ large = false, layerFilter, layerTypeFilter = 'All', searchQuery = '', categoryFilter = '', severityFilter = '', statusFilter = '', fromDate = '', toDate = '' }: {
  large?: boolean; layerFilter?: string; layerTypeFilter?: string; searchQuery?: string
  categoryFilter?: string; severityFilter?: string; statusFilter?: string; fromDate?: string; toDate?: string
}) {
  const refreshKey = useBackendRefresh()
  const [selectedIdx, setSelectedIdx] = useState<number | null>(null)
  const [mapPoints, setMapPoints] = useState<any[]>([])
  const [contextPoints, setContextPoints] = useState<any[]>([])
  const [mapLoading, setMapLoading] = useState(true)
  const [contextLoading, setContextLoading] = useState(true)
  const [mapError, setMapError] = useState('')
  const [contextError, setContextError] = useState('')
  const [retryMap, setRetryMap] = useState(0)
  const [moreReportsInBounds, setMoreReportsInBounds] = useState(false)
  const reportsRequestVersion = useRef(0)
  const [mapBounds, setMapBounds] = useState({ minLat: 23.05, maxLat: 23.45, minLng: 77.15, maxLng: 77.65 })
  const reportBoundsChanged = useCallback((bounds: any) => {
    const next = {
      minLat: Number(bounds.getSouth().toFixed(5)), maxLat: Number(bounds.getNorth().toFixed(5)),
      minLng: Number(bounds.getWest().toFixed(5)), maxLng: Number(bounds.getEast().toFixed(5)),
    }
    setMapBounds((previous) => Object.keys(next).every((key) => previous[key as keyof typeof next] === next[key as keyof typeof next]) ? previous : next)
  }, [])

  useEffect(() => {
    let active = true
    setContextLoading(true)
    gisApi.allLayers().then((res) => {
      if (!active) return
      const features = res.data?.data?.features
      if (!Array.isArray(features)) throw new Error('GIS layers returned an invalid response.')
      const points = features.filter((feature: any) => feature?.properties?.layerType !== 'report'
        && Array.isArray(feature?.geometry?.coordinates) && feature.geometry.coordinates.length >= 2)
        .map((feature: any) => {
          const [longitude, latitude] = feature.geometry.coordinates
          const p = feature.properties || {}
          const layer = String(p.layerType || 'gis feature')
          const label = p.name || p.waterBodyName || p.samplingLocation || p.hotspotCode || p.inspectionCode || p.sampleCode || layer
          const detail = layer === 'waterbody' ? `${formatEnum(p.type || 'waterbody')}${p.isIllustrative ? ' · Illustrative location' : ''}`
            : layer === 'hotspot' ? `${formatEnum(p.riskCategory || '')} calculated risk · ${p.reportCount || 0} reports${p.isIllustrative ? ' · Illustrative' : ''}`
            : layer === 'sampling_point' ? `${p.isVerified ? 'Verified' : p.isSimulated ? 'Simulated' : 'Unverified'} sampling point · ${p.waterBodyName || ''}`
            : `${formatEnum(p.status || layer)}${p.priority ? ` · ${formatEnum(p.priority)}` : ''}`
          return { latitude: Number(latitude), longitude: Number(longitude), label, detail, layer, id: p.id || label }
        }).filter((point: any) => Number.isFinite(point.latitude) && Number.isFinite(point.longitude))
      setContextPoints(points)
      setContextError('')
    }).catch((error) => { if (active) setContextError(apiErrorMessage(error, 'GIS layers could not be loaded.')) })
      .finally(() => { if (active) setContextLoading(false) })
    return () => { active = false }
  }, [refreshKey, retryMap])

  useEffect(() => {
    const requestVersion = ++reportsRequestVersion.current
    setMapLoading(true)
    const timer = window.setTimeout(() => {
      gisApi.reports({ ...mapBounds, size: 500, page: 0,
        ...(categoryFilter ? { category: categoryFilter } : {}),
        ...(severityFilter ? { severity: severityFilter } : {}),
        ...(statusFilter ? { status: statusFilter } : {}),
        ...(fromDate ? { fromDate: new Date(`${fromDate}T00:00:00`).toISOString() } : {}),
        ...(toDate ? { toDate: new Date(`${toDate}T23:59:59.999`).toISOString() } : {}),
      }).then((res) => {
        if (requestVersion !== reportsRequestVersion.current) return
        const features = res.data?.data?.features
        if (!Array.isArray(features)) throw new Error('GIS report layer returned an invalid response.')
        const reports = features.filter((f: any) => {
          const p = f.properties || {}
          return !p.isIllustrative && Array.isArray(f.geometry?.coordinates) && f.geometry.coordinates.length >= 2
            && Number.isFinite(Number(f.geometry.coordinates[0])) && Number.isFinite(Number(f.geometry.coordinates[1]))
            && (statusFilter || !['RESOLVED', 'REJECTED'].includes(String(p.status || '').toUpperCase()))
        })
          .map((f: any) => {
            const [longitude, latitude] = f.geometry.coordinates
            const p = f.properties || {}
            return { latitude: Number(latitude), longitude: Number(longitude), label: p.reportCode || 'Citizen report',
              detail: `${formatEnum(p.category || '')} · ${formatEnum(p.status || '')} · ${formatEnum(p.severity || '')}${p.createdAt ? ` · ${new Date(p.createdAt).toLocaleDateString('en-IN')}` : ''}`,
              layer: 'report', reportCode: p.reportCode, id: p.id, category: p.category || '', severity: p.severity || '', status: p.status || '', createdAt: p.createdAt || '' }
          })
        const uniqueReports = [...new Map(reports.map((report: any) => [report.id ?? report.reportCode, report])).values()]
        setMapPoints(uniqueReports)
        setMoreReportsInBounds(Boolean(res.data?.data?.hasNext))
        setMapError('')
      }).catch((error) => { if (requestVersion === reportsRequestVersion.current) setMapError(apiErrorMessage(error, 'Report locations could not be loaded.')) })
        .finally(() => { if (requestVersion === reportsRequestVersion.current) setMapLoading(false) })
    }, 180)
    return () => window.clearTimeout(timer)
  }, [mapBounds, categoryFilter, severityFilter, statusFilter, fromDate, toDate, refreshKey, retryMap])

  const visiblePoints = useMemo(() => [...contextPoints, ...mapPoints].filter((p) => {
    const priority = !layerFilter || layerFilter === 'All priorities'
      || p.detail.toLowerCase().includes(layerFilter.toLowerCase().split(' ')[0])
    const layer = !layerTypeFilter || layerTypeFilter === 'All' || p.layer === layerTypeFilter || (layerTypeFilter === 'report' && p.layer === 'report')
    const report = p.layer !== 'report' || (
      (!categoryFilter || p.category === categoryFilter)
      && (!severityFilter || p.severity === severityFilter)
      && (!statusFilter || p.status === statusFilter)
      && (!fromDate || (p.createdAt && p.createdAt.slice(0, 10) >= fromDate))
      && (!toDate || (p.createdAt && p.createdAt.slice(0, 10) <= toDate))
    )
    const q = searchQuery.trim().toLowerCase()
    return priority && layer && report && (!q || p.label.toLowerCase().includes(q) || p.detail.toLowerCase().includes(q))
  }), [contextPoints, mapPoints, layerFilter, layerTypeFilter, searchQuery, categoryFilter, severityFilter, statusFilter, fromDate, toDate])

  return <div className={`map-frame ${large ? 'map-large' : ''}`}>
      <MapContainer center={[23.247, 77.397]} zoom={12} scrollWheelZoom={false} zoomControl attributionControl style={{ height: '100%', width: '100%' }}>
      <MapResizeSync />
      <BoundsReporter onChange={reportBoundsChanged} />
      <TileLayer attribution='&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a>' url="https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png" />
      {visiblePoints.map((point, index) => {
        const selected = selectedIdx === index
        const isReport = point.layer === 'report'
        const fillColor = isReport ? '#e58a50' : '#32856d'
        return <CircleMarker key={`${point.layer}-${point.label}-${index}`} center={[point.latitude, point.longitude]}
          radius={selected ? 12 : 8}
          pathOptions={{ color: selected ? '#123d32' : fillColor, fillColor, fillOpacity: 0.9, weight: selected ? 4 : 2 }}
          eventHandlers={{ click: () => setSelectedIdx(index) }}>
          <Popup><div style={{ minWidth: 170 }}><strong style={{ color: '#123d32', fontSize: 14 }}>{point.label}</strong>
            <div style={{ marginTop: 4, color: '#33473d', fontSize: 13 }}>{point.detail}</div>
            <div style={{ marginTop: 6, fontSize: 11.5, color: '#4a5d53' }}>{formatEnum(point.layer)} · {point.latitude.toFixed(5)}, {point.longitude.toFixed(5)}</div>
            {point.reportCode && <Link to={`/app/reports?q=${encodeURIComponent(point.reportCode)}`}>Open report queue</Link>}
          </div></Popup>
        </CircleMarker>
      })}
    </MapContainer>
    {(mapLoading || contextLoading) && <div className="empty-state" role="status">Loading GIS layers…</div>}
    {(mapError || contextError) && <div className="empty-state" role="alert">{mapError || contextError}<br /><button className="button-secondary" onClick={() => setRetryMap((value) => value + 1)}>Retry map layers</button></div>}
    {!mapError && !contextError && moreReportsInBounds && <div className="empty-state" role="status">This view contains more than 500 reported locations. Zoom in to load a smaller map area.</div>}
    {!mapLoading && !contextLoading && !mapError && !contextError && mapPoints.length === 0 && contextPoints.length === 0 && <div className="empty-state" role="status">No map features are currently available.</div>}
    <div className="map-status"><span className="pulse-dot" />GIS MAP · BHOPAL</div>
    {large && <div className="map-legend"><b>Map layers</b><span><i className="legend-lake" />Waterbodies</span><span><i className="legend-report" />Citizen reports</span><span><i className="legend-sample" />Sampling points</span><span className="legend-disclaimer">Illustrative and reported layers</span></div>}
  </div>
}
