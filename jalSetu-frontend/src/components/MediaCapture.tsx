import { useEffect, useMemo, useRef, useState } from 'react'
import { Camera, Film, ImagePlus, LoaderCircle, MicOff, Square, Trash2, Video } from 'lucide-react'

type Props = { label: string; files: File[]; onChange: (files: File[]) => void; multiple?: boolean; allowVideo?: boolean; allowPhoto?: boolean; maxFiles?: number }

export function MediaCapture({ label, files, onChange, multiple = true, allowVideo = false, allowPhoto = true, maxFiles = 5 }: Props) {
  const galleryRef = useRef<HTMLInputElement>(null)
  const videoFileRef = useRef<HTMLInputElement>(null)
  const cameraFileRef = useRef<HTMLInputElement>(null)
  const cameraRef = useRef<HTMLVideoElement>(null)
  const streamRef = useRef<MediaStream | null>(null)
  const recorderRef = useRef<MediaRecorder | null>(null)
  const chunksRef = useRef<Blob[]>([])
  const filesRef = useRef(files)
  const onChangeRef = useRef(onChange)
  const [cameraOpen, setCameraOpen] = useState(false)
  const [cameraReady, setCameraReady] = useState(false)
  const [cameraError, setCameraError] = useState('')
  const [recording, setRecording] = useState(false)
  const [seconds, setSeconds] = useState(0)
  const [error, setError] = useState('')
  filesRef.current = files
  onChangeRef.current = onChange

  useEffect(() => {
    if (!cameraOpen) return
    let active = true
    if (!navigator.mediaDevices?.getUserMedia) {
      setCameraError('Live camera is unavailable in this browser. Use device capture or choose a file.')
      return () => { active = false }
    }
    navigator.mediaDevices.getUserMedia({ video: { facingMode: { ideal: 'environment' } }, audio: false })
      .then((stream) => {
        if (!active) { stream.getTracks().forEach((track) => track.stop()); return }
        streamRef.current = stream
        setCameraReady(true)
        if (cameraRef.current) { cameraRef.current.srcObject = stream; void cameraRef.current.play().catch(() => {}) }
      })
      .catch(() => setCameraError('Camera access was denied or unavailable. You can still use device capture or choose a file.'))
    return () => {
      active = false
      if (recorderRef.current?.state === 'recording') recorderRef.current.stop()
      streamRef.current?.getTracks().forEach((track) => track.stop())
      streamRef.current = null
      setCameraReady(false)
      if (cameraRef.current) cameraRef.current.srcObject = null
    }
  }, [cameraOpen])

  useEffect(() => {
    if (!cameraReady || !cameraRef.current || !streamRef.current) return
    cameraRef.current.srcObject = streamRef.current
    void cameraRef.current.play().catch(() => {})
  }, [cameraReady])

  useEffect(() => {
    if (!recording) return
    const startedAt = Date.now()
    const timer = window.setInterval(() => setSeconds(Math.floor((Date.now() - startedAt) / 1000)), 250)
    return () => window.clearInterval(timer)
  }, [recording])

  useEffect(() => () => {
    if (recorderRef.current?.state === 'recording') recorderRef.current.stop()
    streamRef.current?.getTracks().forEach((track) => track.stop())
  }, [])

  const addFiles = (incoming: File[]) => {
    setError('')
    const accepted = incoming.filter((file) => {
      const isVideo = file.type.startsWith('video/')
      if (isVideo && !allowVideo) { setError('Video is not supported for this evidence type.'); return false }
      if (isVideo && !['video/mp4', 'video/webm', 'video/quicktime'].includes(file.type)) { setError('Choose an MP4, WebM, or MOV video.'); return false }
      if (!isVideo && !['image/jpeg', 'image/png', 'image/webp'].includes(file.type)) { setError('Choose a JPEG, PNG, or WebP image.'); return false }
      if (file.size > (isVideo ? 30 : 5) * 1024 * 1024) { setError(isVideo ? 'Video must be 30 MB or smaller.' : 'Each image must be 5 MB or smaller.'); return false }
      return true
    })
    const existing = filesRef.current
    const combined = [...existing]
    for (const file of accepted) {
      if (combined.some((old) => old.name === file.name && old.size === file.size && old.lastModified === file.lastModified)) continue
      if (!multiple && combined.length > 0) combined.splice(0, combined.length)
      if (combined.length >= maxFiles) { setError(`Choose no more than ${maxFiles} files.`); break }
      combined.push(file)
    }
    filesRef.current = combined
    onChangeRef.current(combined)
  }

  const capturePhoto = () => {
    const video = cameraRef.current
    if (!video || !video.videoWidth || !video.videoHeight) { setCameraError('Camera is not ready yet.'); return }
    const canvas = document.createElement('canvas')
    canvas.width = video.videoWidth; canvas.height = video.videoHeight
    canvas.getContext('2d')?.drawImage(video, 0, 0)
    canvas.toBlob((blob) => {
      if (!blob) { setCameraError('The photo could not be captured.'); return }
      addFiles([new File([blob], `jalsetu-${Date.now()}.jpg`, { type: 'image/jpeg' })])
    }, 'image/jpeg', 0.92)
  }

  const startRecording = () => {
    const stream = streamRef.current
    if (!stream || typeof MediaRecorder === 'undefined') { setCameraError('Video recording is not supported here. Use device video capture or choose a file.'); return }
    try {
      const type = ['video/webm;codecs=vp8', 'video/webm', 'video/mp4'].find((candidate) => MediaRecorder.isTypeSupported(candidate))
      const recorder = type ? new MediaRecorder(stream, { mimeType: type }) : new MediaRecorder(stream)
      recorderRef.current = recorder; chunksRef.current = []
      recorder.ondataavailable = (event) => {
        if (!event.data.size) return
        chunksRef.current.push(event.data)
        if (chunksRef.current.reduce((sum, chunk) => sum + chunk.size, 0) > 30 * 1024 * 1024) {
          setCameraError('Recording reached the 30 MB limit and was stopped.')
          if (recorder.state === 'recording') recorder.stop()
        }
      }
      recorder.onstop = () => {
        const mime = recorder.mimeType || chunksRef.current[0]?.type || 'video/webm'
        const file = new File(chunksRef.current, `jalsetu-${Date.now()}.${mime.includes('mp4') ? 'mp4' : 'webm'}`, { type: mime.split(';')[0] })
        addFiles([file]); setRecording(false); setSeconds(0)
      }
      recorder.start(500); setRecording(true); setCameraError('')
    } catch { setCameraError('Video recording could not start. Use device capture or choose a file.') }
  }

  const closeCamera = () => { if (recorderRef.current?.state === 'recording') recorderRef.current.stop(); setCameraOpen(false); setRecording(false) }
  const previews = useMemo(() => files.map((file) => ({ file, url: URL.createObjectURL(file) })), [files])
  useEffect(() => () => previews.forEach((item) => URL.revokeObjectURL(item.url)), [files])

  return <section className="media-capture" aria-label={label}>
    <strong>{label}</strong>
    <div className="media-capture-actions">
      {allowPhoto && <button type="button" className="button-secondary" onClick={() => { setCameraError(''); setCameraOpen(true) }}><Camera size={15} />Take photo</button>}
      {allowVideo && <button type="button" className="button-secondary" onClick={() => { setCameraError(''); setCameraOpen(true) }}><Video size={15} />Record video</button>}
      {(allowPhoto || !allowVideo) && <button type="button" className="button-secondary" onClick={() => galleryRef.current?.click()}><ImagePlus size={15} />Choose from gallery / files</button>}
      {allowVideo && <button type="button" className="media-file-link" onClick={() => videoFileRef.current?.click()}><Film size={14} />Choose video file</button>}
    </div>
    {allowPhoto && <input ref={galleryRef} hidden type="file" accept="image/jpeg,image/png,image/webp" multiple={multiple} onChange={(event) => { addFiles(Array.from(event.target.files ?? [])); event.target.value = '' }} />}
    {allowVideo && <input ref={videoFileRef} hidden type="file" accept="video/mp4,video/webm,video/quicktime" onChange={(event) => { addFiles(Array.from(event.target.files ?? [])); event.target.value = '' }} />}
    <input ref={cameraFileRef} hidden type="file" accept="image/*" capture="environment" onChange={(event) => { addFiles(Array.from(event.target.files ?? [])); event.target.value = '' }} />
    {cameraOpen && <div className="media-camera-panel">
      {cameraReady ? <video ref={cameraRef} autoPlay playsInline muted aria-label="Live camera preview" /> : <div className="media-camera-pending" role="status"><LoaderCircle className="spin" size={18} />Opening camera…</div>}
      {cameraError && <p role="alert">{cameraError}</p>}
      <div className="media-capture-actions">
        {allowPhoto && cameraReady && <button type="button" className="button-primary" onClick={capturePhoto}><Camera size={15} />Capture photo</button>}
        {allowVideo && cameraReady && (!recording ? <button type="button" className="button-primary" onClick={startRecording}><Video size={15} />Start recording</button>
          : <button type="button" className="button-danger" onClick={() => recorderRef.current?.stop()}><Square size={14} />Stop · {Math.floor(seconds / 60)}:{String(seconds % 60).padStart(2, '0')}</button>)}
        {allowPhoto && cameraError && <button type="button" className="button-secondary" onClick={() => cameraFileRef.current?.click()}><Camera size={14} />Use device photo capture</button>}
        {allowVideo && cameraError && <button type="button" className="button-secondary" onClick={() => videoFileRef.current?.click()}><Video size={14} />Use device video capture</button>}
        <button type="button" className="button-secondary" disabled={recording} onClick={closeCamera}><MicOff size={14} />Close camera</button>
      </div>
    </div>}
    {error && <p className="form-error" role="alert">{error}</p>}
    {previews.length > 0 && <div className="media-preview-grid">{previews.map(({ file, url }) => <figure key={`${file.name}-${file.lastModified}-${file.size}`}>
      {file.type.startsWith('video/') ? <video src={url} controls preload="metadata" /> : <img src={url} alt={`Preview ${file.name}`} />}
      <figcaption>{file.name} · {(file.size / 1024 / 1024).toFixed(1)} MB</figcaption><button type="button" aria-label={`Remove ${file.name}`} onClick={() => onChange(files.filter((item) => item !== file))}><Trash2 size={14} />Remove</button>
    </figure>)}</div>}
  </section>
}
