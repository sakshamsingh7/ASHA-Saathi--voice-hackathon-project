import { useEffect, useState } from 'react'
import { api } from '../api.js'

const SAMPLE_QUESTIONS = [
  'Kiske ghar jaana hai?',
  'Kitni high risk hain?',
  'Kaunse referrals pending hain?',
  'Rekha ka BP kitna tha?'
]

export default function DueScreen({ refreshKey }) {
  const [items, setItems] = useState(null)
  const [question, setQuestion] = useState('')
  const [answer, setAnswer] = useState(null)
  const [busy, setBusy] = useState(false)
  const [hint, setHint] = useState(null)

  useEffect(() => { api.due().then(setItems).catch(() => setItems([])) }, [refreshKey])

  // The placeholder text sits in the box looking exactly like a typed
  // question. Pressing "Poochhiye" on an empty box used to return silently --
  // which looks indistinguishable from the feature being broken. It now says
  // so, instead of doing nothing.
  const ask = async (value) => {
    const q = (value ?? question).trim()
    if (!q) {
      setHint('Pehle koi sawaal likhiye ya neeche se chuniye.')
      return
    }
    setHint(null)
    setBusy(true)
    try {
      setAnswer(await api.ask(q))
    } catch {
      setHint('Server se jawab nahi mila. Dobara koshish kijiye.')
    } finally {
      setBusy(false)
    }
  }

  if (!items) return <p className="empty">Suchi aa rahi hai…</p>

  return (
    <>
      <div className="card">
        <h2>Aaj kiske ghar jaana hai</h2>
        <p className="note">
          High-risk pehle, phir jo sabse zyada late hain. Schedule guideline file se aata hai,
          code se nahi.
        </p>
        {items.length === 0 ? (
          <p className="empty">Aaj koi visit baaki nahi. Nayi visit bolkar darj kijiye.</p>
        ) : (
          <ul className="listing">
            {items.map((it) => (
              <li key={`${it.beneficiaryId}-${it.task}`}>
                <div className="grow">
                  <div className="who">
                    {it.name} {it.highRisk && <span className="tag risk">high risk</span>}
                  </div>
                  <div className="meta">{it.task} · {it.village ?? 'gaon darj nahi'}</div>
                  <div className="meta">
                    {it.status === 'OVERDUE' ? `${it.daysLate} din late` : `Tareekh ${it.dueDate}`}
                  </div>
                </div>
                <span className={`tag ${it.status}`}>
                  {it.status === 'OVERDUE' ? 'late' : it.status === 'TODAY' ? 'aaj' : 'aage'}
                </span>
              </li>
            ))}
          </ul>
        )}
      </div>

      <div className="card">
        <h2>Sawaal poochhiye</h2>
        <div className="row">
          <input
            className="grow"
            value={question}
            onChange={(e) => setQuestion(e.target.value)}
            onKeyDown={(e) => { if (e.key === 'Enter') ask() }}
            placeholder="Yahan likhiye, jaise: Kitni high risk hain?"
          />
          <button className="action" onClick={() => ask()} disabled={busy}>
            {busy ? '...' : 'Poochhiye'}
          </button>
        </div>
        <div className="row wrap" style={{ marginTop: 8 }}>
          {SAMPLE_QUESTIONS.map((q) => (
            <button key={q} className="chip" onClick={() => { setQuestion(q); ask(q) }}>{q}</button>
          ))}
        </div>
        {hint && <p className="note" style={{ color: 'var(--stamp)' }}>{hint}</p>}
        {answer && (
          <div className="banner teal" style={{ marginTop: 10 }}>
            {answer.answer}
            {Array.isArray(answer.records) && (
              <div className="note" style={{ marginTop: 4 }}>
                {answer.records.length} supporting record(s) mile.
              </div>
            )}
          </div>
        )}
        <p className="note">Jawab sirf darj records se banta hai. Jo darj nahi, uska jawab nahi.</p>
      </div>
    </>
  )
}
