import { useEffect, useState } from 'react'
import { Mic as MicIcon } from 'lucide-react'

const NUM = (v) => (v === '' || v === null || v === undefined ? null : Number(v))

const SRC_LABEL = { rules: 'extracted', grok: 'AI', correction: 'corrected', manual: 'manual' }

function SrcBadge({ source }) {
  if (!source) return null
  return <span className={`src-badge ${source}`}>{SRC_LABEL[source] ?? source}</span>
}

const SYMPTOM_LABELS = {
  bleeding: 'khoon aana',
  severe_headache: 'sir dard',
  blurred_vision: 'dhundhla dikhna',
  swelling: 'sujan',
  fits: 'daura',
  high_fever: 'tez bukhar',
  breathlessness: 'saans phoolna',
  pallor: 'pilapan',
  not_feeding: 'doodh nahi pi raha',
  weak_cry: 'kamzor rona',
  fast_breathing: 'saans tez',
  yellow_palms_soles: 'peelapan',
  pus_skin: 'twacha par phunsi',
  umbilicus_discharge: 'nabhi se paani',
  cold_to_touch: 'badan thanda',
  cough_2weeks: 'do hafte se khansi',
  haemoptysis: 'khoon wali khansi',
  weight_loss: 'vajan kam ho raha',
  night_sweats: 'raat ko paseena',
  chest_pain: 'chati mein dard'
}

export default function ConfirmCard({ draft, disclaimer, onSpeak, onRecheck, onConfirm, onCancel, onCorrect, busy, correcting }) {
  const [d, setD] = useState(draft)
  const [dirty, setDirty] = useState(false)

  useEffect(() => { setD(draft); setDirty(false) }, [draft])

  const set = (key, value) => {
    const nextSource = { ...(d.fieldSource ?? {}), [key]: 'manual' }
    setD({ ...d, [key]: value, fieldSource: nextSource })
    setDirty(true)
  }

  const recheck = async () => {
    const updated = await onRecheck({ ...d, edited: true })
    setD(updated)
    setDirty(false)
  }

  const red = d.flags?.filter((f) => f.severity === 'RED') ?? []
  const blocked = (d.questions?.length ?? 0) > 0 && !d.beneficiaryName

  return (
    <div className="card">
      <h2>Yeh sahi hai?</h2>
      {d.grokUsed && (
        <div className="flag INFO">
          <strong>Kuch jagah Groq AI ne bhari hai</strong>
          <small>Danger flags hamesha fixed rules se aate hain, AI se nahi. Jaanch kar lijiye.</small>
        </div>
      )}
      <p className="note">Suna gaya: “{d.rawText}”</p>
      {d.heard && d.heard !== d.rawText.toLowerCase() && (
        <p className="note">App ne padha: {d.heard}</p>
      )}
      <p className="note">Pakka hone ka andaza: {Math.round((d.confidence || 0) * 100)}%</p>

      {d.questions?.length > 0 && (
        <div className="ask">
          <label>App ne ye nahi suna, isliye khali chhoda hai</label>
          <ul style={{ margin: '0 0 0 18px', padding: 0 }}>
            {d.questions.map((q, i) => <li key={i}>{q}</li>)}
          </ul>
        </div>
      )}

      {d.notes?.length > 0 && d.notes.map((n, i) => (
        <p key={i} className="note">• {n}</p>
      ))}

      {d.historicalNotes?.length > 0 && (
        <div className="banner">
          {d.historicalNotes.map((n, i) => <div key={i}>{n}</div>)}
        </div>
      )}

      <div className="fields">
        <div className="full">
          <label htmlFor="name">Naam <SrcBadge source={d.fieldSource?.beneficiaryName} /></label>
          <input id="name" value={d.beneficiaryName ?? ''} onChange={(e) => set('beneficiaryName', e.target.value)} />
        </div>
        <div>
          <label htmlFor="kind">Visit ka prakaar</label>
          <select id="kind" value={d.intent} onChange={(e) => set('intent', e.target.value)}>
            <option value="ANC">Garbhvati checkup</option>
            <option value="HBNC">Navjat shishu</option>
            <option value="HBYC">Chhota bachcha</option>
            <option value="REGISTER">Nayi registration</option>
            <option value="TB">TB lakshan jaanch</option>
            <option value="FP">Parivar niyojan</option>
            <option value="NCD">Sugar/BP screening (adult)</option>
            <option value="IMMUNIZATION">Teeka</option>
            <option value="UNKNOWN">Pata nahi</option>
          </select>
        </div>
        <div>
          <label htmlFor="date">Tareekh</label>
          <input id="date" type="date" value={d.visitDate ?? ''} onChange={(e) => set('visitDate', e.target.value)} />
        </div>
        <div>
          <label htmlFor="month">Garbh ka mahina <SrcBadge source={d.fieldSource?.pregnancyMonth} /></label>
          <input id="month" type="number" min="1" max="10" value={d.pregnancyMonth ?? ''}
                 onChange={(e) => set('pregnancyMonth', NUM(e.target.value))} />
        </div>
        <div>
          <label htmlFor="day">Bachche ki umar (din) <SrcBadge source={d.fieldSource?.scheduleDay} /></label>
          <input id="day" type="number" min="0" value={d.scheduleDay ?? ''}
                 onChange={(e) => set('scheduleDay', NUM(e.target.value))} />
        </div>
        <div>
          <label htmlFor="sys">BP upar <SrcBadge source={d.fieldSource?.bpSys} /></label>
          <input id="sys" type="number" value={d.bpSys ?? ''} onChange={(e) => set('bpSys', NUM(e.target.value))} />
        </div>
        <div>
          <label htmlFor="dia">BP neeche <SrcBadge source={d.fieldSource?.bpDia} /></label>
          <input id="dia" type="number" value={d.bpDia ?? ''} onChange={(e) => set('bpDia', NUM(e.target.value))} />
        </div>
        <div>
          <label htmlFor="temp">Temperature (°F) <SrcBadge source={d.fieldSource?.tempF} /></label>
          <input id="temp" type="number" step="0.1" value={d.tempF ?? ''} onChange={(e) => set('tempF', NUM(e.target.value))} />
        </div>
        <div>
          <label htmlFor="wt">Vajan (kg) <SrcBadge source={d.fieldSource?.weightKg} /></label>
          <input id="wt" type="number" step="0.1" value={d.weightKg ?? ''} onChange={(e) => set('weightKg', NUM(e.target.value))} />
        </div>
        <div>
          <label htmlFor="hb">Hb <SrcBadge source={d.fieldSource?.hb} /></label>
          <input id="hb" type="number" step="0.1" value={d.hb ?? ''} onChange={(e) => set('hb', NUM(e.target.value))} />
        </div>
        <div>
          <label htmlFor="sugar">Blood sugar (mg/dL) <SrcBadge source={d.fieldSource?.sugar} /></label>
          <input id="sugar" type="number" value={d.sugar ?? ''} onChange={(e) => set('sugar', NUM(e.target.value))} />
        </div>
      </div>

      {d.symptoms?.length > 0 && (
        <>
          <h3>Lakshan jo sune gaye</h3>
          <div className="row wrap">
            {d.symptoms.map((s) => (
              <button key={s} className="chip" aria-pressed="true"
                      onClick={() => { set('symptoms', d.symptoms.filter((x) => x !== s)) }}>
                {SYMPTOM_LABELS[s] ?? s} ✕
              </button>
            ))}
          </div>
          <p className="note">Galat hai to dabaa kar hata dijiye, phir dobara jaanch kijiye.</p>
        </>
      )}

      {d.flags?.length > 0 && (
        <>
          <h3>Jaanch ka nateeja</h3>
          {d.flags.map((f) => (
            <div key={f.ruleId} className={`flag ${f.severity}`}>
              <strong>{f.hi}</strong>
              <small>{f.en} · {f.source}</small>
            </div>
          ))}
        </>
      )}

      {dirty && (
        <div className="banner">
          Aapne kuch badla hai. Save karne se pehle dobara jaanch kijiye, taki danger-sign naye
          numbers par chalein.
        </div>
      )}

      {onCorrect && (
        <div className="row wrap" style={{ marginTop: 10 }}>
          <button className="action quiet" onClick={onCorrect} disabled={busy}>
            <MicIcon size={14} style={{ verticalAlign: '-2px', marginRight: 4 }} />
            {correcting ? 'Sun raha hai, correction boliye...' : 'Bolkar thik karein'}
          </button>
        </div>
      )}

      <div className="row wrap" style={{ marginTop: 14 }}>
        <button className="action quiet" onClick={() => onSpeak(d.readBack)}>Dobara suniye</button>
        <button className="action quiet" onClick={recheck} disabled={busy}>Dobara jaanchiye</button>
        <button
          className={`action grow ${red.length ? 'danger' : ''}`}
          onClick={() => onConfirm({ ...d, edited: dirty || d.edited })}
          disabled={busy || dirty || blocked}
        >
          {red.length ? 'Save karke refer kijiye' : 'Haan, sahi hai'}
        </button>
        <button className="action quiet" onClick={onCancel}>Hata dijiye</button>
      </div>

      <p className="note" style={{ marginTop: 10 }}>
        Bol kar bhi jawab de sakti hain: “haan sahi hai” ya “nahi galat hai”.
      </p>
      {blocked && <p className="note">Naam bharna zaroori hai, tabhi record ban sakta hai.</p>}
      {disclaimer && <p className="note" style={{ marginTop: 12 }}>{disclaimer}</p>}
    </div>
  )
}
