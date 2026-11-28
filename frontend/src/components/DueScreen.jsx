import { useEffect, useState } from 'react'
import { api } from '../api.js'

export default function DueScreen({ refreshKey }) {
  const [items, setItems] = useState(null)
  const [question, setQuestion] = useState('')
  const [answer, setAnswer] = useState(null)

  useEffect(() => { api.due().then(setItems).catch(() => setItems([])) }, [refreshKey])

  const ask = async () => {
    if (!question.trim()) return
    setAnswer(await api.ask(question))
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
            placeholder="Kiske ghar jaana hai? Kitni high risk hain?"
          />
          <button className="action" onClick={ask}>Poochhiye</button>
        </div>
        {answer && <p style={{ marginTop: 10 }}>{answer.answer}</p>}
        <p className="note">Jawab sirf darj records se banta hai. Jo darj nahi, uska jawab nahi.</p>
      </div>
    </>
  )
}
