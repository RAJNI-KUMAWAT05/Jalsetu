import { useEffect, useRef, useState } from 'react'
import { Mic, MicOff, RotateCcw, Trash2 } from 'lucide-react'

type SpeechResult = { transcript: string }
type SpeechEvent = { resultIndex: number; results: ArrayLike<ArrayLike<SpeechResult>> }
type SpeechErrorEvent = { error: string }
type SpeechRecognitionLike = {
  lang: string; interimResults: boolean; continuous: boolean
  onresult: ((event: SpeechEvent) => void) | null
  onerror: ((event: SpeechErrorEvent) => void) | null
  onend: (() => void) | null
  start(): void; stop(): void; abort(): void
}
type SpeechWindow = Window & { SpeechRecognition?: new () => SpeechRecognitionLike; webkitSpeechRecognition?: new () => SpeechRecognitionLike }

export function SpeechDescription({ value, onChange, disabled = false }: { value: string; onChange: (value: string) => void; disabled?: boolean }) {
  const [language, setLanguage] = useState('en-IN')
  const [recording, setRecording] = useState(false)
  const [seconds, setSeconds] = useState(0)
  const [message, setMessage] = useState('')
  const [error, setError] = useState('')
  const recognitionRef = useRef<SpeechRecognitionLike | null>(null)
  const recordingRef = useRef(false)
  const editedRef = useRef(false)
  const lastGeneratedRef = useRef('')
  const initialTextRef = useRef('')
  const supportsSpeech = typeof window !== 'undefined' && !!((window as SpeechWindow).SpeechRecognition || (window as SpeechWindow).webkitSpeechRecognition)

  useEffect(() => {
    if (!recording) return
    const interval = window.setInterval(() => setSeconds((time) => time + 1), 1000)
    return () => window.clearInterval(interval)
  }, [recording])

  useEffect(() => () => {
    recordingRef.current = false
    recognitionRef.current?.abort()
    recognitionRef.current = null
  }, [])

  const stop = () => { recordingRef.current = false; recognitionRef.current?.stop(); setRecording(false) }
  const start = () => {
    const SpeechRecognition = (window as SpeechWindow).SpeechRecognition || (window as SpeechWindow).webkitSpeechRecognition
    if (!SpeechRecognition) { setError('Voice recognition is not supported in this browser. You can type your description instead.'); return }
    setError(''); setMessage('Listening... Speak your pollution description.'); setSeconds(0)
    initialTextRef.current = value.trimEnd()
    editedRef.current = false
    lastGeneratedRef.current = ''
    const recognition = new SpeechRecognition()
    recognition.lang = language; recognition.interimResults = true; recognition.continuous = true
    recognition.onresult = (event) => {
      let transcript = ''
      for (let index = 0; index < event.results.length; index++) transcript += `${event.results[index][0]?.transcript || ''} `
      const clean = transcript.trim()
      if (!clean || editedRef.current) return
      const next = [initialTextRef.current, clean].filter(Boolean).join(initialTextRef.current ? ' ' : '')
      if (next !== lastGeneratedRef.current) { lastGeneratedRef.current = next; onChange(next) }
    }
    recognition.onerror = (event) => {
      recordingRef.current = false; setRecording(false)
      setError(event.error === 'not-allowed' || event.error === 'service-not-allowed'
        ? 'Microphone permission is required to dictate a description.'
        : event.error === 'network' ? 'Voice recognition could not connect. Check your connection and try again.'
          : event.error === 'no-speech' ? 'No speech was detected. Try again or type your description.'
            : 'Voice recognition stopped unexpectedly. You can retry or type your description.')
      setMessage('')
    }
    recognition.onend = () => {
      if (recordingRef.current) { recordingRef.current = false; setRecording(false) }
      if (lastGeneratedRef.current) setMessage('Speech converted to text successfully.')
      recognitionRef.current = null
    }
    recognitionRef.current = recognition; recordingRef.current = true; setRecording(true)
    try { recognition.start() } catch { recordingRef.current = false; setRecording(false); setError('Voice recognition could not start. You can type your description instead.') }
  }
  const handleEdit = (next: string) => {
    if (recordingRef.current) editedRef.current = true
    setMessage(''); setError(''); onChange(next)
  }
  const formatTime = `${Math.floor(seconds / 60).toString().padStart(2, '0')}:${(seconds % 60).toString().padStart(2, '0')}`

  return <div className="speech-description">
    <textarea required minLength={10} maxLength={3000} rows={4} value={value} disabled={disabled} onChange={(event) => handleEdit(event.target.value)} placeholder="Describe what you saw, when it started, and any details that could help our team…" />
    <div className="speech-tools">
      <label>Voice language<select value={language} onChange={(event) => setLanguage(event.target.value)} disabled={recording || disabled}><option value="en-IN">English (India)</option><option value="hi-IN">Hindi (India)</option></select></label>
      {!recording ? <button type="button" className="button-secondary" onClick={start} disabled={disabled}><Mic size={15} />Speak Description</button>
        : <><span className="speech-listening"><i /><i /><i /><i />Listening · {formatTime}</span><button type="button" className="button-secondary" onClick={stop}><MicOff size={15} />Stop Recording</button></>}
      {value && <button type="button" className="speech-text-action" onClick={() => { editedRef.current = true; recordingRef.current = false; recognitionRef.current?.abort(); recognitionRef.current = null; setRecording(false); onChange(''); setMessage(''); setError('') }} disabled={disabled}><Trash2 size={14} />Clear</button>}
      {(value || error) && <button type="button" className="speech-text-action" onClick={start} disabled={disabled || recording}><RotateCcw size={14} />Retry</button>}
    </div>
    {message && <small className="speech-feedback" role="status">{message}</small>}
    {error && <small className="speech-feedback speech-error" role="alert">{error}</small>}
  </div>
}
