import { useEffect, useState } from 'react'
import { api, fetchJson } from '../api'
import Layout from '../components/Layout'
import Notice from '../components/Notice'

export default function Provisioning({ user }) {
  const [data, setData] = useState(null)
  const [msg, setMsg] = useState({ type: '', text: '' })

  async function load() {
    const d = await fetchJson('/api/ui/provisioning')
    setData(d)
  }

  useEffect(() => { load() }, [])

  async function saveProvider(e, key) {
    e.preventDefault()
    const fd = new FormData(e.target)
    const body = Object.fromEntries(fd.entries())
    const res = await api.post(`/api/ui/provisioning/${key}`, body)
    setMsg(res?.ok ? { type: 'success', text: 'Saved.' } : { type: 'error', text: 'Save failed.' })
    load()
  }

  async function processQueue() {
    await api.post('/api/ui/provisioning/process', {})
    setMsg({ type: 'success', text: 'Queue processed.' })
    load()
  }

  const stats = data?.stats || {}
  const providers = data?.providers || {}
  const jobs = data?.jobs || []

  return (
    <Layout user={user}>
      <section className="page-header">
        <div>
          <h1>Provisioning</h1>
          <div className="subtle">Connect external identity providers.</div>
        </div>
        <div className="actions">
          <button onClick={processQueue}>Process queue</button>
        </div>
      </section>

      <Notice type={msg.type}>{msg.text}</Notice>

      <section className="grid three">
        <article className="panel stat-card">
          <div className="stat-value">{stats.pending ?? 0}</div>
          <div className="stat-label">Pending jobs</div>
        </article>
        <article className="panel stat-card">
          <div className="stat-value">{stats.failed ?? 0}</div>
          <div className="stat-label">Failed jobs</div>
        </article>
        <article className="panel stat-card">
          <div className="stat-value">{stats.healthyLinks ?? 0}</div>
          <div className="stat-label">Healthy links</div>
        </article>
      </section>

      <section className="grid two" style={{ marginTop: 18 }}>
        {Object.entries(providers).map(([key, prov]) => (
          <article className="panel" key={key}>
            <h2>{prov.label}</h2>
            <p className="muted">{prov.description}</p>
            {prov.enabled && !prov.configured && (
              <div className="notice error">{prov.configurationError}</div>
            )}
            <form onSubmit={e => saveProvider(e, key)} className="grid" style={{ marginTop: 12 }}>
              <div>
                <label>Enable</label>
                <select name="enabled" defaultValue={prov.enabled ? '1' : '0'}>
                  <option value="0">Disabled</option>
                  <option value="1">Enabled</option>
                </select>
              </div>
              {key === 'google' && <GoogleFields />}
              {key === 'microsoft' && <MicrosoftFields />}
              {key === 'hubspot' && <HubSpotFields />}
              {key === 'zoho' && <ZohoFields />}
              <div className="actions"><button type="submit">Save</button></div>
            </form>
          </article>
        ))}
      </section>

      <section className="panel" style={{ marginTop: 18 }}>
        <h2>Recent jobs</h2>
        <div className="table-wrap">
          <table>
            <thead><tr><th>Provider</th><th>Operation</th><th>Status</th><th>Attempts</th><th>Error</th><th>Created</th></tr></thead>
            <tbody>
              {jobs.length ? jobs.map((j, i) => (
                <tr key={i}>
                  <td>{j.provider}</td>
                  <td>{j.operation}</td>
                  <td><span className="badge">{j.status}</span></td>
                  <td>{j.attempts}</td>
                  <td>{j.lastError || '—'}</td>
                  <td>{j.createdAt}</td>
                </tr>
              )) : <tr><td colSpan={6} className="muted">No jobs yet.</td></tr>}
            </tbody>
          </table>
        </div>
      </section>
    </Layout>
  )
}

function GoogleFields() {
  return (
    <>
      <div>
        <label>Auth mode</label>
        <select name="authMode"><option value="service_account">Service account</option><option value="bearer">Bearer token</option></select>
      </div>
      <div><label>Service account JSON</label><textarea name="serviceAccountJson" /></div>
      <div><label>Delegated admin email</label><input name="delegatedAdminEmail" /></div>
      <div><label>Org unit path</label><input name="orgUnitPath" /></div>
      <div><label>Default password</label><input name="defaultPassword" /></div>
      <div>
        <label>Force password change</label>
        <select name="forcePasswordChange"><option value="1">Yes</option><option value="0">No</option></select>
      </div>
    </>
  )
}

function MicrosoftFields() {
  return (
    <>
      <div><label>Tenant ID</label><input name="tenantId" /></div>
      <div><label>Client ID</label><input name="clientId" /></div>
      <div><label>Client secret</label><input name="clientSecret" type="password" /></div>
      <div><label>Default password</label><input name="defaultPassword" /></div>
    </>
  )
}

function HubSpotFields() {
  return (
    <>
      <div><label>Private app token</label><input name="accessToken" type="password" /></div>
      <div><label>Role ID</label><input name="roleId" /></div>
      <div><label>Primary team ID</label><input name="primaryTeamId" /></div>
      <div><label>Secondary team IDs</label><input name="secondaryTeamIds" placeholder="comma-separated" /></div>
    </>
  )
}

function ZohoFields() {
  return (
    <>
      <div><label>Access token</label><input name="accessToken" type="password" /></div>
      <div><label>Base URL</label><input name="baseUrl" defaultValue="https://cliq.zoho.com" /></div>
      <div><label>Team IDs</label><input name="teamIds" placeholder="comma-separated" /></div>
      <div><label>Channel IDs</label><input name="channelIds" placeholder="comma-separated" /></div>
    </>
  )
}
