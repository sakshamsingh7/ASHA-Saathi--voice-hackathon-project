import { Wifi, WifiOff, Sparkles, Mic } from 'lucide-react'

export default function StatusStrip({ status, apiError, onRetry }) {
  const speechAvailable = typeof window !== 'undefined'
    && !!(window.SpeechRecognition || window.webkitSpeechRecognition)

  return (
    <div className="status-strip">
      <span className="status-chip" data-ok={apiError ? 'false' : 'true'}>
        {apiError ? <WifiOff size={12} /> : <Wifi size={12} />}
        {apiError ? 'Server se judne mein dikkat' : 'Server se juda hai'}
      </span>
      <span className="status-chip" data-ok={status?.grokEnabled ? 'true' : 'partial'}>
        <Sparkles size={12} />
        {status?.grokEnabled ? 'Grok AI on' : 'Grok AI off (sab kuch phir bhi chalta hai)'}
      </span>
      <span className="status-chip" data-ok={speechAvailable ? 'true' : 'partial'}>
        <Mic size={12} />
        {speechAvailable ? 'Mic available (browser)' : 'Mic is browser mein nahi, likh kar bhejiye'}
      </span>
      {apiError && (
        <button className="chip" onClick={onRetry}>Dobara koshish</button>
      )}
    </div>
  )
}
