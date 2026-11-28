import { useEffect, useState } from 'react'
import { Home, Mic, ClipboardList, AlertTriangle, Wallet, PlayCircle } from 'lucide-react'
import { api } from './api.js'
import Dashboard from './components/Dashboard.jsx'
import SpeakScreen from './components/SpeakScreen.jsx'
import DueScreen from './components/DueScreen.jsx'
import RiskScreen from './components/RiskScreen.jsx'
import ClaimScreen from './components/ClaimScreen.jsx'
import DemoScreen from './components/DemoScreen.jsx'
import HistoryScreen from './components/HistoryScreen.jsx'
import HandoverScreen from './components/HandoverScreen.jsx'
import StatusStrip from './components/StatusStrip.jsx'

const TABS = [
  { id: 'home', label: 'Ghar', icon: Home },
  { id: 'speak', label: 'Bolkar', icon: Mic },
  { id: 'due', label: 'Aaj', icon: ClipboardList },
  { id: 'risk', label: 'Risk', icon: AlertTriangle },
  { id: 'claim', label: 'Hisaab', icon: Wallet }
]

/** The rules version is a long "a + b + c + d" string; show the first source and a count. */
function shortRules(version) {
  if (!version) return '...'
  const parts = version.split('+').map((p) => p.trim()).filter(Boolean)
  if (parts.length <= 1) return version
  return `${parts[0]} +${parts.length - 1} more`
}

export default function App() {
  const [tab, setTab] = useState('home')
  const [config, setConfig] = useState(null)
  const [status, setStatus] = useState(null)
  const [error, setError] = useState(null)
  const [refreshKey, setRefreshKey] = useState(0)
  const [drill, setDrill] = useState(null) // { type: 'history'|'handover', id }
  const [showDemo, setShowDemo] = useState(false)

  const loadAll = () => {
    api.config().then(setConfig).catch(() => setError('Server se baat nahi ho payi. Backend chalu hai?'))
    api.status().then(setStatus).catch(() => setStatus(null))
  }

  useEffect(() => { loadAll() }, [])

  const afterSave = () => { setRefreshKey((k) => k + 1); setError(null) }
  const afterReset = () => { afterSave(); loadAll() }

  return (
    <div className="shell">
      <header className="top">
        <div className="row-top">
          <div className="head-text">
            <h1>ASHA Saathi</h1>
            <p className="tagline">Bolkar record, khud ka hisaab</p>
          </div>
          <button className="demo-btn" onClick={() => setShowDemo(true)}>
            <PlayCircle size={15} />Demo
          </button>
        </div>
        <span className="rules-pill" title={config?.rulesVersion ?? ''}>
          Rules: {shortRules(config?.rulesVersion)}
        </span>
      </header>

      <StatusStrip status={status} apiError={error} onRetry={loadAll} />
      <div className="demo-badge" style={{ marginBottom: 8 }}>DEMO DATA · synthetic village</div>

      {error && <div className="banner">{error}</div>}
      {config && !drill && !showDemo && (
        <div className={`banner ${config.grokEnabled ? 'grok' : ''}`}>
          {config.grokEnabled
            ? 'Grok AI fallback on: khali jagah bharne ke liye. Danger flags hamesha fixed rules se aate hain, AI se nahi.'
            : 'Grok key set nahi hai. Poora app phir bhi chalta hai: parsing aur danger-sign rules server par hi chalte hain.'}
        </div>
      )}

      {showDemo && (
        <DemoScreen config={config} onReset={afterReset} onSaved={afterSave} onClose={() => setShowDemo(false)} />
      )}

      {!showDemo && drill?.type === 'history' && (
        <HistoryScreen
          beneficiaryId={drill.id}
          onClose={() => setDrill(null)}
          onOpenHandover={(visitId) => setDrill({ type: 'handover', id: visitId })}
        />
      )}
      {!showDemo && drill?.type === 'handover' && (
        <HandoverScreen visitId={drill.id} onClose={() => setDrill(null)} />
      )}

      {!showDemo && !drill && tab === 'home' && (
        <Dashboard
          refreshKey={refreshKey}
          onStartVisit={() => setTab('speak')}
          onOpenTab={setTab}
          onOpenHistory={(id) => setDrill({ type: 'history', id })}
        />
      )}
      {!showDemo && !drill && tab === 'speak' && <SpeakScreen config={config} onSaved={afterSave} />}
      {!showDemo && !drill && tab === 'due' && <DueScreen refreshKey={refreshKey} />}
      {!showDemo && !drill && tab === 'risk' && <RiskScreen refreshKey={refreshKey} />}
      {!showDemo && !drill && tab === 'claim' && <ClaimScreen refreshKey={refreshKey} />}

      {!showDemo && (
        <nav className="tabs">
          {TABS.map((t) => {
            const Icon = t.icon
            return (
              <button
                key={t.id}
                onClick={() => { setTab(t.id); setDrill(null) }}
                aria-current={tab === t.id && !drill ? 'page' : undefined}
              >
                <span className="nav-icon"><Icon size={18} /></span>
                {t.label}
              </button>
            )
          })}
        </nav>
      )}
    </div>
  )
}
