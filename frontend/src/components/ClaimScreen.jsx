import { useEffect, useState } from 'react'
import { api } from '../api.js'

export default function ClaimScreen({ refreshKey }) {
  const [sheet, setSheet] = useState(null)

  useEffect(() => { api.claims().then(setSheet).catch(() => setSheet(null)) }, [refreshKey])

  if (!sheet) return <p className="empty">Hisaab ban raha hai…</p>

  return (
    <div className="card">
      <h2>Mahine ka hisaab · {sheet.month}</h2>
      <p className="note">{sheet.visitsRecorded} visit darj hui. Ginti hamesha sahi hai.</p>

      {sheet.lines.length === 0 ? (
        <p className="empty">Is mahine abhi koi claim-yogya kaam darj nahi hua.</p>
      ) : (
        <table>
          <thead>
            <tr>
              <th>Kaam</th>
              <th className="num">Ginti</th>
              <th className="num">Rate</th>
              <th className="num">Rakam</th>
            </tr>
          </thead>
          <tbody>
            {sheet.lines.map((l) => (
              <tr key={l.code}>
                <td>
                  {l.label}
                  {!l.rateVerified && <div className="note">Rate state order se milayein</div>}
                </td>
                <td className="num">{l.count}</td>
                <td className="num">{l.rateInr ?? '—'}</td>
                <td className="num">{l.amountInr ?? '—'}</td>
              </tr>
            ))}
            <tr>
              <td><strong>Confirmed rate ka jod</strong></td>
              <td className="num"></td>
              <td className="num"></td>
              <td className="num"><strong>₹{sheet.verifiedTotalInr}</strong></td>
            </tr>
          </tbody>
        </table>
      )}

      {sheet.linesNeedingRateCheck > 0 && (
        <div className="banner">
          {sheet.linesNeedingRateCheck} line ki rate abhi confirm nahi hai. App sirf wahi rakam
          jodta hai jiska rate pakka hai, taki claim mein galti na ho.
        </div>
      )}

      <div className="row" style={{ marginTop: 12 }}>
        <a className="action grow" href="/api/claims/export.csv" style={{ textAlign: 'center', textDecoration: 'none' }}>
          ANM ko dene ke liye sheet utariye
        </a>
      </div>
      <p className="note" style={{ marginTop: 10 }}>{sheet.note}</p>
    </div>
  )
}
