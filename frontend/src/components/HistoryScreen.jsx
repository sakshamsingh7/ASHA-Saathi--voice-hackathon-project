import { useEffect, useState } from 'react'
import { X } from 'lucide-react'
import { api } from '../api.js'

const VITAL_LABELS = { bp: 'BP', weightKg: 'Vajan (kg)', tempF: 'Temperature', hb: 'Hb', sugar: 'Sugar' }

export default function HistoryScreen({ beneficiaryId, onClose, onOpenHandover }) {
  const [data, setData] = useState(null)
  const [error, setError] = useState(null)

  useEffect(() => {
    setData(null)
    api.history(beneficiaryId).then(setData).catch(() => setError(true))
  }, [beneficiaryId])

  if (error) return <div className="card"><p className="empty">History load nahi ho payi.</p></div>
  if (!data) return <p className="empty">Load ho raha hai...</p>

  const { beneficiary: b, timeline, lastKnown } = data

  return (
    <>
      <div className="card">
        <div className="row" style={{ justifyContent: 'space-between' }}>
          <h2>{b.name}</h2>
          <button className="chip" onClick={onClose}><X size={14} /></button>
        </div>
        <p className="note">
          {b.type} · {b.village ?? 'gaon darj nahi'} {b.age ? `· ${b.age} saal` : ''}
        </p>
        {b.highRisk && (
          <div className="flag RED">
            <strong>High-risk</strong>
            <small>{b.highRiskReason}</small>
          </div>
        )}

        <h3>Pichhla record</h3>
        {Object.keys(lastKnown).length === 0 ? (
          <p className="note">Koi naap abhi tak darj nahi hai.</p>
        ) : (
          <div className="fields">
            {Object.entries(lastKnown).map(([key, v]) => (
              <div key={key}>
                <label>{VITAL_LABELS[key] ?? key}</label>
                <div><strong>{v.value}</strong> <span className="note">({v.date})</span></div>
              </div>
            ))}
          </div>
        )}
      </div>

      <div className="card">
        <h2>Visit timeline</h2>
        {timeline.length === 0 ? (
          <p className="empty">Koi visit darj nahi hai.</p>
        ) : (
          timeline.map((v) => (
            <div key={v.id} className="timeline-item" data-severity={v.severity}>
              <div className="who">{v.kind} · {v.visitDate}</div>
              <div className="meta">
                {v.bpSys && `BP ${v.bpSys}/${v.bpDia} `}
                {v.weightKg && `Vajan ${v.weightKg}kg `}
                {v.tempF && `Temp ${v.tempF} `}
                {v.hb && `Hb ${v.hb} `}
                {v.sugar && `Sugar ${v.sugar} `}
              </div>
              {v.symptoms && <div className="meta">Lakshan: {v.symptoms}</div>}
              {v.referred && (
                <button className="chip" style={{ marginTop: 6 }} onClick={() => onOpenHandover(v.id)}>
                  ANM handover dekhiye
                </button>
              )}
            </div>
          ))
        )}
      </div>
    </>
  )
}
