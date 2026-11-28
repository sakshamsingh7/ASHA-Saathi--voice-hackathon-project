import { useEffect, useState } from 'react'
import { Mic, AlertTriangle, ClipboardCheck, Syringe, Search, Users } from 'lucide-react'
import { api } from '../api.js'

function timeOfDayHindi() {
  const h = new Date().getHours()
  if (h < 12) return 'Suprabhat'
  if (h < 17) return 'Namaste'
  return 'Shubh sandhya'
}

export default function Dashboard({ refreshKey, onStartVisit, onOpenTab, onOpenHistory }) {
  const [due, setDue] = useState(null)
  const [highRisk, setHighRisk] = useState(null)
  const [visits, setVisits] = useState(null)
  const [audit, setAudit] = useState([])
  const [search, setSearch] = useState('')
  const [beneficiaries, setBeneficiaries] = useState([])
  const [showAll, setShowAll] = useState(false)

  useEffect(() => {
    api.due().then(setDue).catch(() => setDue([]))
    api.highRisk().then(setHighRisk).catch(() => setHighRisk([]))
    api.audit().then(setAudit).catch(() => setAudit([]))
    fetch('/api/visits').then((r) => r.json()).then(setVisits).catch(() => setVisits([]))
    fetch('/api/beneficiaries').then((r) => r.json()).then(setBeneficiaries).catch(() => setBeneficiaries([]))
  }, [refreshKey])

  if (!due || !highRisk || !visits) return <p className="empty">Dashboard load ho raha hai...</p>

  const today = new Date().toISOString().slice(0, 10)
  const overdue = due.filter((d) => d.status === 'OVERDUE').length
  const dueToday = due.filter((d) => d.status === 'TODAY').length
  const pendingReferrals = visits.filter((v) => v.referred).length
  const completedToday = visits.filter((v) => v.visitDate === today).length

  const matches = search.trim().length >= 2
    ? beneficiaries.filter((b) => b.name?.toLowerCase().includes(search.trim().toLowerCase()))
    : []

  // Newest-created first, so anyone added by voice today (a fresh
  // registration) surfaces at the top rather than being buried among the
  // 14 seeded demo names.
  const allSorted = [...beneficiaries].sort((a, b) => (b.createdOn ?? '').localeCompare(a.createdOn ?? ''))

  return (
    <>
      <p className="greeting">{timeOfDayHindi()}! Aapke <strong>{due.length}</strong> kaam aaj ke liye taiyar hain.</p>

      <button className="start-visit-cta" onClick={onStartVisit}>
        <span className="icon-circle"><Mic size={24} /></span>
        <span>
          <div className="label">Visit bolkar record karein</div>
          <div className="sub">Hindi, Marathi ya English mein boliye</div>
        </span>
      </button>

      <div className="tile-grid">
        <button className={`tile ${overdue > 0 ? 'urgent' : ''}`} onClick={() => onOpenTab('due')}>
          <span className="tile-number">{overdue}</span>
          <span className="tile-label">Overdue visits</span>
        </button>
        <button className={`tile ${highRisk.length > 0 ? 'attention' : ''}`} onClick={() => onOpenTab('risk')}>
          <span className="tile-number">{highRisk.length}</span>
          <span className="tile-label">High-priority review</span>
        </button>
        <button className={`tile ${pendingReferrals > 0 ? 'urgent' : ''}`} onClick={() => onOpenTab('risk')}>
          <span className="tile-number">{pendingReferrals}</span>
          <span className="tile-label">Pending referrals</span>
        </button>
        <button className="tile good" onClick={() => onOpenTab('claim')}>
          <span className="tile-number">{completedToday}</span>
          <span className="tile-label">Aaj complete hui</span>
        </button>
      </div>

      <div className="card">
        <h2><Search size={16} style={{ verticalAlign: '-3px', marginRight: 6 }} />Household khojiye</h2>
        <input
          placeholder="Naam likhiye, jaise Rekha ya Vithal"
          value={search}
          onChange={(e) => setSearch(e.target.value)}
        />
        {matches.length > 0 && (
          <ul className="listing" style={{ marginTop: 8 }}>
            {matches.slice(0, 6).map((b) => (
              <li key={b.id}>
                <div className="grow">
                  <div className="who">{b.name}</div>
                  <div className="meta">{b.type} · {b.village ?? 'gaon darj nahi'}</div>
                </div>
                <button className="chip" onClick={() => onOpenHistory(b.id)}>History</button>
              </li>
            ))}
          </ul>
        )}

        <button className="chip" style={{ marginTop: 10 }} onClick={() => setShowAll((v) => !v)}>
          <Users size={13} style={{ verticalAlign: '-2px', marginRight: 4 }} />
          {showAll ? 'Chhupayiye' : `Sabhi ${beneficiaries.length} dekhiye (seeded + naye)`}
        </button>

        {showAll && (
          <ul className="listing" style={{ marginTop: 8 }}>
            {allSorted.map((b) => (
              <li key={b.id}>
                <div className="grow">
                  <div className="who">
                    {b.name}
                    {b.createdOn === today && <span className="tag risk" style={{ marginLeft: 6 }}>Naya</span>}
                  </div>
                  <div className="meta">{b.type} · {b.village ?? 'gaon darj nahi'} · {b.createdOn}</div>
                </div>
                <button className="chip" onClick={() => onOpenHistory(b.id)}>History</button>
              </li>
            ))}
          </ul>
        )}
      </div>

      <div className="card">
        <h2>Aaj ka kaam</h2>
        <div className="row wrap">
          <button className="chip" onClick={() => onOpenTab('due')}>
            <ClipboardCheck size={13} style={{ verticalAlign: '-2px', marginRight: 4 }} />
            {dueToday} aaj due
          </button>
          <button className="chip" onClick={() => onOpenTab('due')}>
            <Syringe size={13} style={{ verticalAlign: '-2px', marginRight: 4 }} />
            Immunization bhi isi list mein
          </button>
          <button className="chip" onClick={() => onOpenTab('risk')}>
            <AlertTriangle size={13} style={{ verticalAlign: '-2px', marginRight: 4 }} />
            {highRisk.length} high-risk
          </button>
        </div>
      </div>

      <div className="card">
        <h2>Recent activity</h2>
        {audit.length === 0 ? (
          <p className="empty">Abhi kuch darj nahi hua. Pehli visit bolkar shuru kijiye.</p>
        ) : (
          <ul className="listing">
            {audit.slice(0, 6).map((a) => (
              <li key={a.id}>
                <div className="grow">
                  <div className="who">{a.action.replaceAll('_', ' ').toLowerCase()}</div>
                  <div className="meta">{a.detail}</div>
                </div>
              </li>
            ))}
          </ul>
        )}
      </div>
    </>
  )
}
