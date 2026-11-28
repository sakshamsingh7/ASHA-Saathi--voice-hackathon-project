import { useEffect, useRef, useState } from 'react'
import { X, Play, RotateCcw, CheckCircle2, Download } from 'lucide-react'
import { api } from '../api.js'

export default function DemoScreen({ config, onReset, onSaved, onClose }) {
  const [script, setScript] = useState(null)
  const [log, setLog] = useState([])
  const [running, setRunning] = useState(false)
  const [activeStep, setActiveStep] = useState(null)
  const [finished, setFinished] = useState(false)
  const [handover, setHandover] = useState(null)
  const bottomRef = useRef(null)
  const cancelled = useRef(false)

  useEffect(() => {
    api.demoScript().then((s) => setScript(s.steps)).catch(() => setScript([]))
    return () => { cancelled.current = true }
  }, [])

  useEffect(() => {
    bottomRef.current?.scrollIntoView({ behavior: 'smooth', block: 'end' })
  }, [log, handover])

  const append = (entry) => setLog((l) => [...l, entry])
  const pause = (ms) => new Promise((r) => setTimeout(r, ms))

  /** Runs one scripted step against the real backend. Never throws upward. */
  const runStep = async (step) => {
    setActiveStep(step.id)
    try {
      if (step.type === 'visit' || step.type === 'correction') {
        let draft = await api.parse(step.say, step.language, false)

        if (step.type === 'correction') {
          append({
            step, phase: 'before',
            transcript: step.say,
            summary: `Pehle suna: BP ${draft.bpSys ?? '-'}/${draft.bpDia ?? '-'}`,
            flags: draft.flags ?? []
          })
          await pause(1400)
          draft = await api.correct(draft, step.correction)
          append({
            step, phase: 'corrected',
            transcript: step.correction,
            summary: `Correction ke baad: BP ${draft.bpSys ?? '-'}/${draft.bpDia ?? '-'}`,
            flags: draft.flags ?? []
          })
          await pause(900)
        }

        if (draft.questions?.length > 0) {
          append({
            step, phase: 'blocked',
            transcript: step.say,
            summary: 'App ne save nahi kiya, pehle sawaal poochha: ' + draft.questions.join(' / '),
            flags: draft.flags ?? []
          })
          return
        }

        const visit = await api.save(draft)
        onSaved?.()
        append({
          step, phase: 'saved',
          transcript: step.say,
          summary: `${visit.beneficiaryName} · ${visit.kind}${visit.referred ? ' · REFER' : ''}`,
          detail: [
            visit.bpSys ? `BP ${visit.bpSys}/${visit.bpDia}` : null,
            visit.weightKg ? `${visit.weightKg} kg` : null,
            visit.tempF ? `${visit.tempF}°F` : null,
            visit.sugar ? `sugar ${visit.sugar}` : null,
            visit.symptoms || null
          ].filter(Boolean).join(' · '),
          notes: draft.notes ?? [],
          historical: draft.historicalNotes ?? [],
          flags: draft.flags ?? [],
          visitId: visit.id
        })
        return
      }

      if (step.type === 'ask') {
        const res = await api.ask(step.question)
        append({
          step, phase: 'ask',
          transcript: step.question,
          summary: res.answer,
          detail: `${(res.records ?? []).length} supporting record(s) from the database`
        })
        return
      }

      if (step.type === 'handover') {
        const visits = await fetch('/api/visits').then((r) => r.json())
        const referred = visits.find((v) => v.referred)
        if (!referred) {
          append({ step, phase: 'blocked', summary: 'Koi referral nahi mila, handover nahi bana.' })
          return
        }
        const sheet = await api.handover(referred.id)
        setHandover(sheet)
        append({
          step, phase: 'saved',
          summary: `Handover taiyar: ${sheet.beneficiaryName}`,
          detail: `${sheet.firedRules.length} rule(s) cited · missing: ${sheet.missingInformation.join(', ') || 'none'}`
        })
        return
      }

      if (step.type === 'report') {
        const sheet = await api.claims()
        append({
          step, phase: 'saved',
          summary: `${sheet.visitsRecorded} visits is mahine darj hui`,
          detail: `${sheet.lines.length} claim line(s) · confirmed total ₹${sheet.verifiedTotalInr} · ${sheet.linesNeedingRateCheck} line(s) need rate check`
        })
        // Trigger the actual CSV download so the recording shows the file arriving.
        const link = document.createElement('a')
        link.href = '/api/claims/export.csv'
        link.download = 'asha-claim-sheet.csv'
        document.body.appendChild(link)
        link.click()
        document.body.removeChild(link)
        return
      }
    } catch (e) {
      append({ step, phase: 'error', summary: 'Is step mein dikkat aayi: ' + (e?.message ?? 'unknown') })
    } finally {
      setActiveStep(null)
    }
  }

  /** The full autopilot: reset, run every step with pauses, end on the report. */
  const playAll = async () => {
    if (!script?.length) return
    cancelled.current = false
    setRunning(true)
    setFinished(false)
    setLog([])
    setHandover(null)
    try {
      await api.demoReset()
      onReset?.()
      append({ step: { id: 0, title: 'Fresh start', narration: 'Database reset to the synthetic village.' }, phase: 'saved', summary: 'Demo data reset' })
      await pause(900)

      for (const step of script) {
        if (cancelled.current) break
        await runStep(step)
        await pause(1500)
      }
      setFinished(true)
    } finally {
      setRunning(false)
      setActiveStep(null)
    }
  }

  const reset = async () => {
    await api.demoReset().catch(() => {})
    setLog([]); setHandover(null); setFinished(false)
    onReset?.()
  }

  if (!script) return <p className="empty">Script load ho raha hai…</p>

  return (
    <>
      <div className="card">
        <div className="row" style={{ justifyContent: 'space-between' }}>
          <h2>Guided demo</h2>
          {onClose && <button className="chip" onClick={onClose}><X size={14} /></button>}
        </div>
        <p className="note">
          Ek click mein poora workflow: reset se lekar claim sheet download tak. Har step asli
          backend aur database se guzarta hai — kuch bhi mock nahi hai.
        </p>
        <div className="row wrap" style={{ marginTop: 10 }}>
          <button className="action grow" onClick={playAll} disabled={running}>
            <Play size={15} style={{ verticalAlign: '-2px', marginRight: 6 }} />
            {running ? `Chal raha hai… (step ${activeStep ?? '-'} / ${script.length})` : 'Poora demo chalayen'}
          </button>
          <button className="action quiet" onClick={reset} disabled={running}>
            <RotateCcw size={14} style={{ verticalAlign: '-2px', marginRight: 4 }} />Reset
          </button>
        </div>
        {!config?.grokEnabled && (
          <p className="note" style={{ marginTop: 8 }}>
            Yeh demo deterministic rules ke saath bina AI key ke bhi chalta hai.
          </p>
        )}
      </div>

      {log.length > 0 && (
        <div className="card">
          <h2>Live run</h2>
          {log.map((entry, i) => {
            const red = (entry.flags ?? []).filter((f) => f.severity === 'RED')
            return (
              <div key={i} className="timeline-item" data-severity={red.length ? 'RED' : undefined}>
                <div className="who">
                  {entry.step.id ? `${entry.step.id}. ` : ''}{entry.step.title}
                  {entry.phase === 'saved' && <CheckCircle2 size={13} style={{ verticalAlign: '-2px', marginLeft: 6, color: 'var(--teal)' }} />}
                </div>
                {entry.step.narration && <div className="meta">{entry.step.narration}</div>}
                {entry.transcript && <div className="meta" style={{ fontStyle: 'italic' }}>“{entry.transcript}”</div>}
                <div className="meta"><strong>{entry.summary}</strong></div>
                {entry.detail && <div className="meta">{entry.detail}</div>}
                {entry.historical?.map((h, j) => <div key={j} className="meta">⏱ {h}</div>)}
                {entry.notes?.filter((n) => n.includes('lakshan')).map((n, j) => (
                  <div key={j} className="meta">↔ {n}</div>
                ))}
                {(entry.flags ?? []).map((f) => (
                  <div key={f.ruleId} className={`flag ${f.severity}`} style={{ marginTop: 6 }}>
                    <strong>{f.en}</strong>
                    <small>{f.source}</small>
                  </div>
                ))}
              </div>
            )
          })}
          <div ref={bottomRef} />
        </div>
      )}

      {handover && (
        <div className="handover-sheet">
          <h2>ANM Referral Summary</h2>
          <div className="kv"><b>Beneficiary</b><span>{handover.beneficiaryName}</span></div>
          <div className="kv"><b>Visit date</b><span>{String(handover.visitDate)}</span></div>
          <div className="kv"><b>Status</b><span>{handover.referralStatus}</span></div>
          {Object.entries(handover.measurements).map(([k, v]) => (
            <div className="kv" key={k}><b>{k}</b><span>{String(v)}</span></div>
          ))}
          {handover.firedRules.map((r, i) => (
            <div key={i} className={`flag ${r.severity}`}>
              <strong>{r.reason}</strong>
              <small>{r.source} · {r.rulesVersion}</small>
            </div>
          ))}
          <p className="note">{handover.generatedNote}</p>
        </div>
      )}

      {finished && (
        <div className="card">
          <h2>Demo poora hua</h2>
          <p className="note">
            Claim sheet CSV download ho chuki hai. Reset dabakar dobara chala sakti hain.
          </p>
          <div className="row wrap" style={{ marginTop: 8 }}>
            <a className="action teal" href="/api/claims/export.csv" download
               style={{ textDecoration: 'none', textAlign: 'center' }}>
              <Download size={14} style={{ verticalAlign: '-2px', marginRight: 6 }} />
              CSV dobara download kijiye
            </a>
          </div>
        </div>
      )}
    </>
  )
}
