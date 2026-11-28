import { useEffect, useState } from 'react'
import { api } from '../api.js'

export default function RiskScreen({ refreshKey }) {
  const [women, setWomen] = useState(null)
  const [trail, setTrail] = useState([])

  useEffect(() => {
    api.highRisk().then(setWomen).catch(() => setWomen([]))
    api.audit().then(setTrail).catch(() => setTrail([]))
  }, [refreshKey])

  if (!women) return <p className="empty">Suchi aa rahi hai…</p>

  return (
    <>
      <div className="card">
        <h2>High-risk suchi</h2>
        <p className="note">
          ANM ko dikhane ke liye. Jab bhi koi RED danger sign darj hota hai, naam apne aap
          is suchi mein aa jata hai.
        </p>
        {women.length === 0 ? (
          <p className="empty">Abhi koi high-risk case darj nahi hai.</p>
        ) : (
          <ul className="listing">
            {women.map((w) => (
              <li key={w.id}>
                <div className="grow">
                  <div className="who">{w.name}</div>
                  <div className="meta">{w.village ?? 'gaon darj nahi'} · {w.rchId ?? 'RCH ID nahi'}</div>
                  <div className="meta">{w.highRiskReason ?? 'Danger sign darj hua'}</div>
                  {w.edd && <div className="meta">Sambhavit delivery: {w.edd}</div>}
                </div>
                <span className="tag risk">refer</span>
              </li>
            ))}
          </ul>
        )}
      </div>

      <div className="card">
        <h2>Kya kya save hua</h2>
        <p className="note">Har record ka hisaab. Kuch bhi chupke se nahi badalta.</p>
        <ul className="listing">
          {trail.slice(0, 12).map((a) => (
            <li key={a.id}>
              <div className="grow">
                <div className="who">{a.action.replaceAll('_', ' ').toLowerCase()}</div>
                <div className="meta">{a.detail}</div>
                <div className="meta">{String(a.at).replace('T', ' ').slice(0, 16)}</div>
              </div>
            </li>
          ))}
          {trail.length === 0 && <p className="empty">Abhi kuch darj nahi hua.</p>}
        </ul>
      </div>
    </>
  )
}
