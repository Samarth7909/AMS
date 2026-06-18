import { useEffect, useState } from 'react'
import { api, fetchJson } from '../api'
import Layout from '../components/Layout'
import Notice from '../components/Notice'

export default function Settings({ user }) {
  const [data, setData] = useState(null)
  const [msg, setMsg] = useState({ type: '', text: '' })
  const [plainToken, setPlainToken] = useState('')

  async function load() {
    const d = await fetchJson('/api/ui/settings')
    setData(d)
  }

  useEffect(() => { load() }, [])

  async function saveGeneral(e) {
    e.preventDefault()
    const fd = new FormData(e.target)
    const res = await api.post('/api/ui/settings/general', {
      appName: fd.get('appName'),
      organizationName: fd.get('organizationName'),
      appUrl: fd.get('appUrl'),
      updateManifestUrl: fd.get('updateManifestUrl'),
    })
    setMsg(res?.ok ? { type: 'success', text: 'General settings saved.' } : { type: 'error', text: 'Save failed.' })
  }

  async function createToken(e) {
    e.preventDefault()
    const fd = new FormData(e.target)
    const res = await api.post('/api/ui/settings/api-token', {
      name: fd.get('name'),
      scopes: fd.get('scopes'),
    })
    if (res?.ok) {
      const d = await res.json()
      setPlainToken(d.plainToken || '')
      load()
    }
  }

  async function deleteToken(id) {
    if (!confirm('Delete this token?')) return
    await api.delete(`/api/ui/settings/api-token/${id}`)
    load()
  }

  async function saveSaml(e) {
    e.preventDefault()
    const fd = new FormData(e.target)
    const body = Object.fromEntries(fd.entries())
    const res = await api.post('/api/ui/settings/saml', body)
    setMsg(res?.ok ? { type: 'success', text: 'SAML settings saved.' } : { type: 'error', text: 'Save failed.' })
  }

  const s = data?.settings || {}

  return (
    <Layout user={user}>
      <section className="page-header">
        <div>
          <h1>Settings</h1>
          <div className="subtle">General app configuration, API tokens, and Google SAML.</div>
        </div>
      </section>

      <Notice type={msg.type}>{msg.text}</Notice>

      <section className="grid two">
        <article className="panel">
          <h2>General</h2>
          <form onSubmit={saveGeneral} className="grid">
            <div><label>App name</label><input name="appName" defaultValue={s.app_name || 'AMS'} /></div>
            <div><label>Organization</label><input name="organizationName" defaultValue={s.organization_name || ''} /></div>
            <div><label>App URL</label><input name="appUrl" defaultValue={s.app_url || ''} /></div>
            <div><label>Update manifest URL</label><input name="updateManifestUrl" defaultValue={s.update_manifest_url || ''} /></div>
            <div className="actions"><button type="submit">Save general settings</button></div>
          </form>
        </article>

        <article className="panel">
          <h2>API tokens</h2>
          {plainToken && (
            <div className="notice success">
              Newly created token — copy it now:
              <div className="code">{plainToken}</div>
            </div>
          )}
          <form onSubmit={createToken} className="grid">
            <div><label>Token name</label><input name="name" defaultValue="Primary API token" /></div>
            <div><label>Scopes</label><input name="scopes" defaultValue="users:read,users:write,webhooks:receive" /></div>
            <div className="actions"><button type="submit">Create token</button></div>
          </form>
          <div className="table-wrap" style={{ marginTop: 18 }}>
            <table>
              <thead><tr><th>Name</th><th>Hint</th><th>Last used</th><th></th></tr></thead>
              <tbody>
                {data?.tokens?.length ? data.tokens.map(t => (
                  <tr key={t.id}>
                    <td>{t.name}</td>
                    <td>{t.tokenHint}</td>
                    <td>{t.lastUsedAt || '—'}</td>
                    <td>
                      <button className="btn-danger" onClick={() => deleteToken(t.id)}>Delete</button>
                    </td>
                  </tr>
                )) : <tr><td colSpan={4} className="muted">No tokens.</td></tr>}
              </tbody>
            </table>
          </div>
        </article>
      </section>

      <section className="panel" style={{ marginTop: 18 }}>
        <h2>Google SAML</h2>
        <p className="muted">Configure Google Workspace as the IdP.</p>
        <form onSubmit={saveSaml} className="grid">
          <div className="row">
            <div>
              <label>Enable SAML</label>
              <select name="samlEnabled" defaultValue={s.saml_enabled || '0'}>
                <option value="0">Disabled</option>
                <option value="1">Enabled</option>
              </select>
            </div>
            <div>
              <label>NameID format</label>
              <input name="samlNameidFormat" defaultValue={s.saml_nameid_format || ''} placeholder="Leave blank for Google default" />
            </div>
          </div>
          <div><label>Google IdP entity ID</label><input name="samlGoogleEntityId" defaultValue={s.saml_google_entity_id || ''} /></div>
          <div><label>Google SSO URL</label><input name="samlGoogleSsoUrl" defaultValue={s.saml_google_sso_url || ''} /></div>
          <div><label>Google X.509 certificate</label><textarea name="samlGoogleCertificate" defaultValue={s.saml_google_certificate || ''} /></div>
          <div className="row">
            <div><label>SP Entity ID override</label><input name="samlSpEntityId" defaultValue={s.saml_sp_entity_id || ''} /></div>
            <div><label>SP ACS URL override</label><input name="samlSpAcsUrl" defaultValue={s.saml_sp_acs_url || ''} /></div>
          </div>
          <div><label>RelayState</label><input name="samlRelayState" defaultValue={s.saml_relay_state || ''} placeholder="Optional" /></div>
          <div className="actions"><button type="submit">Save SAML settings</button></div>
        </form>
      </section>
    </Layout>
  )
}
