import { useEffect, useState } from 'react'
import { api, fetchJson } from '../api'
import Layout from '../components/Layout'
import Notice from '../components/Notice'

export default function Webhooks({ user }) {
  const [data, setData] = useState(null)
  const [msg, setMsg] = useState({ type: '', text: '' })

  async function load() {
    const d = await fetchJson('/api/ui/webhooks')
    setData(d)
  }

  useEffect(() => { load() }, [])

  async function handleCreate(e) {
    e.preventDefault()
    const fd = new FormData(e.target)
    const body = Object.fromEntries(fd.entries())
    const res = await api.post('/api/ui/webhooks', body)
    if (res?.ok) { e.target.reset(); load() }
    else setMsg({ type: 'error', text: 'Failed to create webhook.' })
  }

  async function handleDelete(id) {
    if (!confirm('Delete this webhook?')) return
    await api.delete(`/api/ui/webhooks/${id}`)
    load()
  }

  async function processQueue() {
    await api.post('/api/ui/webhooks/process', {})
    setMsg({ type: 'success', text: 'Queue processed.' })
  }

  return (
    <Layout user={user}>
      <section className="page-header">
        <div>
          <h1>Webhooks</h1>
          <div className="subtle">Outbound subscriptions and inbound endpoint.</div>
        </div>
        <div className="actions">
          <button onClick={processQueue}>Process queue</button>
        </div>
      </section>

      <Notice type={msg.type}>{msg.text}</Notice>

      <section className="panel">
        <h2>Inbound webhook secret</h2>
        <div className="code">{data?.inboundSecret || '—'}</div>
        <p className="muted" style={{ marginTop: 8 }}>
          Use this as the HMAC secret for <code>X-AMS-Signature</code> on inbound requests to{' '}
          <code>/api/v1/webhooks/inbound</code>.
        </p>
      </section>

      <section className="panel" style={{ marginTop: 18 }}>
        <h2>Add subscription</h2>
        <form onSubmit={handleCreate} className="grid">
          <div className="row">
            <div><label>Name</label><input name="name" required /></div>
            <div><label>Endpoint URL</label><input name="endpointUrl" type="url" required /></div>
          </div>
          <div className="row">
            <div><label>Shared secret</label><input name="sharedSecret" /></div>
            <div><label>Events (comma-separated or *)</label><input name="events" defaultValue="*" /></div>
          </div>
          <div className="row">
            <div>
              <label>Direction</label>
              <select name="direction">
                <option value="outbound">Outbound</option>
                <option value="bidirectional">Bidirectional</option>
              </select>
            </div>
            <div>
              <label>Status</label>
              <select name="status">
                <option value="active">Active</option>
                <option value="inactive">Inactive</option>
              </select>
            </div>
          </div>
          <div className="actions"><button type="submit">Create webhook</button></div>
        </form>
      </section>

      <section className="panel" style={{ marginTop: 18 }}>
        <h2>Subscriptions</h2>
        <div className="table-wrap">
          <table>
            <thead>
              <tr><th>Name</th><th>Endpoint</th><th>Events</th><th>Direction</th><th>Status</th><th>Last code</th><th></th></tr>
            </thead>
            <tbody>
              {data?.webhooks?.length ? data.webhooks.map(w => (
                <tr key={w.id}>
                  <td>{w.name}</td>
                  <td>{w.endpointUrl}</td>
                  <td>{w.events}</td>
                  <td>{w.direction}</td>
                  <td><span className={`badge ${w.status === 'active' ? 'badge-green' : 'badge-red'}`}>{w.status}</span></td>
                  <td>{w.lastResponseCode || '—'}</td>
                  <td>
                    <button className="btn-danger" onClick={() => handleDelete(w.id)}>Delete</button>
                  </td>
                </tr>
              )) : <tr><td colSpan={7} className="muted">No webhooks configured.</td></tr>}
            </tbody>
          </table>
        </div>
      </section>
    </Layout>
  )
}
