const json = async (res) => {
  if (!res.ok) throw new Error(`${res.status} ${res.statusText}`)
  return res.json()
}

const post = (url, body) =>
  fetch(url, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(body)
  }).then(json)

export const api = {
  config: () => fetch('/api/config').then(json),
  status: () => fetch('/api/status').then(json),
  parse: (text, language, useGrok = false) => post('/api/parse', { text, language, useGrok }),
  correct: (draft, correctionText) => post('/api/parse/correct', { draft, correctionText }),
  preview: (draft) => post('/api/preview', draft),
  save: (draft) => post('/api/visits', draft),
  due: () => fetch('/api/due').then(json),
  completeFollowUp: (beneficiaryId, kind, note) => post('/api/due/complete', { beneficiaryId, kind, note }),
  highRisk: () => fetch('/api/high-risk').then(json),
  claims: () => fetch('/api/claims').then(json),
  ask: (question) => post('/api/ask', { question }),
  audit: () => fetch('/api/audit').then(json),
  history: (id) => fetch(`/api/beneficiaries/${id}/history`).then(json),
  handover: (visitId) => fetch(`/api/handover/${visitId}`).then(json),
  demoScript: () => fetch('/api/demo/script').then(json),
  demoReset: () => post('/api/demo/reset', {})
}
