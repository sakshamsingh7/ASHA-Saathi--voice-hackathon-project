import { useEffect, useRef, useState } from 'react'
import { Mic } from 'lucide-react'
import { api } from '../api.js'
import ConfirmCard from './ConfirmCard.jsx'

const LANGS = [
  { id: 'hi-IN', label: 'हिन्दी' },
  { id: 'mr-IN', label: 'मराठी' },
  { id: 'en-IN', label: 'English' }
]

const EXAMPLES = [
  'Aaj Rekha ke ghar gayi, aath mahine ka garbh, BP 160 by 100, sir dard aur sujan',
  'आज सुनीताच्या घरी गेले, सात महिन्यांची गरोदर, बीपी 150/100',
  'Pooja ke bachche ki visit, 21 din ka hai, vajan 2.3 kg, doodh nahi pi raha',
  'Vithal ko do hafte se khansi hai, raat ko paseena aata hai, vajan kam ho raha',
  'Shahu ka blood sugar 210 hai, BP normal hai',
  'Manisha ko antara injection diya aur samjhaya',
  'Vihaan ko aaj BCG aur OPV ka teeka laga diya'
]

function formatTimer(sec) {
  const m = String(Math.floor(sec / 60)).padStart(2, '0')
  const s = String(sec % 60).padStart(2, '0')
  return `${m}:${s}`
}

export default function SpeakScreen({ config, onSaved, initialPrompt }) {
  const [lang, setLang] = useState('hi-IN')
  const [text, setText] = useState('')
  const [listening, setListening] = useState(false)
  const [awaitingAnswer, setAwaitingAnswer] = useState(false)
  const [correctionMode, setCorrectionMode] = useState(false)
  const [draft, setDraft] = useState(null)
  const [busy, setBusy] = useState(false)
  const [saved, setSaved] = useState(null)
  const [message, setMessage] = useState(null)
  const [seconds, setSeconds] = useState(0)
  const [aiMode, setAiMode] = useState(true)

  const recognition = useRef(null)
  const pending = useRef(null) // the draft a spoken "haan" would save
  const timerRef = useRef(null)
  const accumulated = useRef('')     // final speech segments heard so far, this round
  const silenceTimer = useRef(null)  // resets on every result; fires = "she's really done"
  const finalized = useRef(false)    // guards against finishing twice (manual stop + onend)

  useEffect(() => {
    if (listening) {
      setSeconds(0)
      timerRef.current = setInterval(() => setSeconds((s) => s + 1), 1000)
    } else {
      clearInterval(timerRef.current)
    }
    return () => clearInterval(timerRef.current)
  }, [listening])

  // How long to wait, after speech stops, before treating the sentence as
  // finished. Chrome's own SpeechRecognition cuts off almost instantly on any
  // brief pause when run in its default (non-continuous) mode -- a half-
  // second breath mid-sentence was enough to end it. continuous:true stops
  // that auto-cutoff; this timer then decides what "done talking" actually
  // means, reset on every new word heard.
  const SILENCE_GRACE_MS = 2200

  const clearSilenceTimer = () => {
    if (silenceTimer.current) clearTimeout(silenceTimer.current)
    silenceTimer.current = null
  }

  /** One round of listening. In correction mode the transcript is a fix, not a new visit. */
  const listen = (forCorrection = false) => {
    const Recog = window.SpeechRecognition || window.webkitSpeechRecognition
    if (!Recog) {
      setMessage('Is browser mein mic nahi chalta. Chrome kholiye ya neeche likh dijiye.')
      return
    }
    const r = new Recog()
    r.lang = lang
    r.continuous = true
    r.interimResults = true
    r.maxAlternatives = 1
    accumulated.current = ''
    finalized.current = false

    const finish = () => {
      if (finalized.current) return
      finalized.current = true
      clearSilenceTimer()
      const heard = accumulated.current.trim()
      try { r.stop() } catch { /* already stopped */ }
      if (!heard) {
        setListening(false)
        setMessage('Kuch sunai nahi diya. Dobara boliye ya likh dijiye.')
        return
      }
      if (forCorrection) {
        submitCorrection(heard)
      } else {
        setText(heard)
        submit(heard)
      }
    }

    r.onresult = (e) => {
      let finalChunk = ''
      for (let i = e.resultIndex; i < e.results.length; i++) {
        if (e.results[i].isFinal) finalChunk += e.results[i][0].transcript
      }
      if (finalChunk) accumulated.current = (accumulated.current + ' ' + finalChunk).trim()
      // Any sound at all -- interim or final -- means she's still talking,
      // so push the "are you done" clock back out.
      clearSilenceTimer()
      silenceTimer.current = setTimeout(finish, SILENCE_GRACE_MS)
    }
    r.onerror = (e) => {
      if (e.error === 'no-speech') {
        // Not a real error -- just means nothing was heard yet. Keep the mic
        // open rather than treating a quiet moment as a failure.
        return
      }
      finalized.current = true
      clearSilenceTimer()
      setListening(false)
      setCorrectionMode(false)
      setMessage(
        e.error === 'not-allowed'
          ? 'Mic ki anumati nahi mili. Browser mein mic allow kijiye.'
          : 'Mic se awaaz nahi aayi. Dobara dabaiye ya likh dijiye.'
      )
    }
    r.onend = () => {
      setListening(false)
      // Browsers sometimes end the session on their own (long total silence,
      // tab backgrounded). Whatever was heard up to that point still counts.
      if (!finalized.current) finish()
    }

    recognition.current = r
    setMessage(null)
    setListening(true)
    r.start()
  }

  const stopListening = () => {
    clearSilenceTimer()
    finalized.current = true
    const heard = accumulated.current.trim()
    recognition.current?.stop()
    setListening(false)
    if (heard) {
      if (correctionMode) submitCorrection(heard)
      else { setText(heard); submit(heard) }
    }
  }

  /** Reads the record back, then listens for her yes or no without a tap. */
  const speakThenListen = (sentence, listenAfter) => {
    if (!window.speechSynthesis || !sentence) {
      if (listenAfter) listen()
      return
    }
    const u = new SpeechSynthesisUtterance(sentence)
    u.lang = lang
    u.rate = 0.95
    u.onend = () => {
      if (listenAfter) {
        setAwaitingAnswer(true)
        listen()
      }
    }
    window.speechSynthesis.cancel()
    window.speechSynthesis.speak(u)
  }

  const submit = async (value, useGrok = false) => {
    const sentence = (value ?? text).trim()
    if (!sentence) return
    setBusy(true)
    setSaved(null)
    try {
      // With a key set and AI mode on, every sentence goes to the LLM, not just
      // the low-confidence ones. The rules still decide every danger flag.
      const wantGrok = useGrok || (aiMode && config?.grokEnabled)
      const d = await api.parse(sentence, lang, wantGrok)

      if (d.intent === 'CONFIRM_YES' && pending.current) {
        setAwaitingAnswer(false)
        await save(pending.current)
        return
      }
      if (d.intent === 'CONFIRM_NO' && pending.current) {
        setAwaitingAnswer(false)
        pending.current = null
        setDraft(null)
        setText('')
        setMessage('Theek hai, hata diya. Dobara boliye.')
        speakThenListen('Theek hai, dobara boliye.', false)
        return
      }
      if (d.intent?.startsWith('CONFIRM')) {
        setMessage('Pehle visit ki baat boliye, phir haan ya nahi.')
        return
      }

      setAwaitingAnswer(false)
      setDraft(d)
      pending.current = d
      speakThenListen(d.readBack, true)
    } catch {
      setMessage('Server ne jawab nahi diya. Backend chalu hai? Dobara koshish kijiye.')
    } finally {
      setBusy(false)
    }
  }

  /** Applies a spoken fix to the SAME open draft instead of starting a new visit. */
  const submitCorrection = async (correctionText) => {
    setCorrectionMode(false)
    if (!pending.current) return
    setBusy(true)
    try {
      const updated = await api.correct(pending.current, correctionText)
      setDraft(updated)
      pending.current = updated
      speakThenListen(updated.readBack, true)
    } catch {
      setMessage('Correction apply nahi hui. Dobara boliye.')
    } finally {
      setBusy(false)
    }
  }

  const startCorrection = () => {
    setCorrectionMode(true)
    listen(true)
  }

  const save = async (toSave) => {
    setBusy(true)
    try {
      const visit = await api.save(toSave)
      setSaved(visit)
      setDraft(null)
      pending.current = null
      setText('')
      setMessage(null)
      onSaved?.()
      speakThenListen('Record save ho gaya.', false)
    } catch {
      setMessage('Record save nahi hua. Server ne mana kar diya, dobara koshish kijiye.')
    } finally {
      setBusy(false)
    }
  }

  return (
    <>
      <div className="mic-stage">
        <div className="mic-wrap">
          {listening && <div className="mic-ring pulse" />}
          <button
            className="mic"
            data-listening={listening}
            onClick={listening ? stopListening : () => listen(false)}
            aria-label={listening ? 'Sun raha hai, rokne ke liye dabaiye' : 'Bolne ke liye dabaiye'}
          >
            <Mic size={26} style={{ marginBottom: 4 }} />
            <div>{listening ? (awaitingAnswer ? 'Jawab suniye' : correctionMode ? 'Correction suniye' : 'Sun raha hai') : 'Bolne ke liye dabaiye'}</div>
          </button>
        </div>

        {listening && (
          <>
            <div className="waveform"><span /><span /><span /><span /><span /><span /></div>
            <div className="rec-timer">{formatTimer(seconds)}</div>
          </>
        )}

        <p className="mic-help">
          {awaitingAnswer
            ? 'Ab sirf "haan sahi hai" ya "nahi galat hai" boliye.'
            : correctionMode
              ? 'Jo galat hai use boliye, jaise "BP 150 by 100 tha" ya "naam Sunita nahi, Suman hai".'
              : 'Visit ke baad jaise bolti hain waise boliye. App sirf sunta hai, apne se kuch nahi bharta.'}
        </p>
        {!awaitingAnswer && !correctionMode && (
          <p className="mic-help">
            Number dheere boliye: "BP 150 bata 100". Phone kabhi-kabhi galat sunta hai, isliye
            har record aapko dikhaya jata hai.
          </p>
        )}
      </div>

      <div className="row wrap" style={{ justifyContent: 'center' }}>
        {LANGS.map((l) => (
          <button key={l.id} className="chip" aria-pressed={lang === l.id} onClick={() => setLang(l.id)}>
            {l.label}
          </button>
        ))}
      </div>

      <div className="row wrap" style={{ justifyContent: 'center', marginTop: 8 }}>
        <button
          className="chip"
          aria-pressed={aiMode && !!config?.grokEnabled}
          disabled={!config?.grokEnabled}
          onClick={() => setAiMode((v) => !v)}
          title={config?.grokEnabled
            ? 'AI mode: har sentence Groq GPT OSS se extract hoga. Danger flags phir bhi fixed rules se.'
            : 'GROQ_API_KEY set nahi hai, isliye AI mode band hai.'}
        >
          {config?.grokEnabled
            ? (aiMode ? 'AI mode ON — khulkar boliye' : 'AI mode OFF — sirf rules')
            : 'AI mode (key nahi hai)'}
        </button>
      </div>

      {message && <div className="banner">{message}</div>}

      <div className="card">
        <h2>Ya likh kar bhejiye</h2>
        <textarea
          value={text}
          onChange={(e) => setText(e.target.value)}
          placeholder="Aaj Sunita ke ghar gayi, saat mahine ka garbh, BP 150 by 100…"
        />
        <div className="row" style={{ marginTop: 10 }}>
          <button className="action grow" onClick={() => submit()} disabled={busy || !text.trim()}>
            {busy ? 'Padh raha hai…' : 'Record banayiye'}
          </button>
        </div>
        <h3>Namune</h3>
        <div className="row wrap">
          {EXAMPLES.map((ex, i) => (
            <button key={i} className="chip" onClick={() => { setText(ex); submit(ex) }}>
              {ex.slice(0, 34)}…
            </button>
          ))}
        </div>
      </div>

      {saved && (
        <div className="card">
          <h2>Record save ho gaya</h2>
          <p className="note">
            {saved.beneficiaryName} · {saved.kind} · {saved.visitDate}
            {saved.referred ? ' · refer kiya gaya' : ''}
          </p>
          <p className="note">
            Claim codes: {saved.incentiveCodes || 'koi nahi'}. Mahine ka hisaab tab mein dikh jayega.
          </p>
        </div>
      )}

      {draft && (
        <>
          {config?.grokEnabled && (draft.confidence ?? 1) < 0.55 && !draft.grokUsed && (
            <div className="banner grok">
              Confidence kam hai. <button className="chip" onClick={() => submit(draft.rawText, true)}>
                AI se madad lijiye
              </button>
            </div>
          )}
          <ConfirmCard
            draft={draft}
            disclaimer={config?.disclaimer}
            onSpeak={(s) => speakThenListen(s, false)}
            onRecheck={(d) => api.preview(d).then((r) => { setDraft(r); pending.current = r; return r })}
            onConfirm={save}
            onCorrect={startCorrection}
            correcting={correctionMode && listening}
            onCancel={() => { setDraft(null); pending.current = null; setAwaitingAnswer(false) }}
            busy={busy}
          />
        </>
      )}
    </>
  )
}
