export async function reverseGeocode(latitude: number, longitude: number): Promise<string> {
  const params = new URLSearchParams({ format: 'jsonv2', lat: String(latitude), lon: String(longitude) })
  const response = await fetch(`https://nominatim.openstreetmap.org/reverse?${params}`, {
    headers: { Accept: 'application/json', 'Accept-Language': 'en-IN,en;q=0.8' },
    signal: AbortSignal.timeout(10_000),
  })
  if (!response.ok) throw new Error('Address lookup is temporarily unavailable.')
  const result = await response.json() as { display_name?: string }
  const address = result.display_name?.trim()
  if (!address) throw new Error('No readable address was found for this location.')
  return address
}
