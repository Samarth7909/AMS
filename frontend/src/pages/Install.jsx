import { useState } from 'react'
import { useNavigate } from 'react-router-dom'
import Notice from '../components/Notice'

export default function Install() {
  const [dbDriver, setDbDriver] = useState('mysql')
  const [msg, setMsg] = useState({ type: '', text: '' })
  const [done, setDone] = useState(false)
  const navigate = useNavigate()

  async function handleSubmit(e) {
    e.preventDefault()
    const fd = new FormData(e.target)
    const res = await fetch('/install', {
      method: 'POST',
      credentials: 'include',
      body: fd,
    })
    if (res.redirected && res.url.includes('done')) {
      setDone(true)
    } else if (res.ok || res.redirected) {
      navigate('/login')
    } else {
      setMsg({ type: 'error', text: 'Installation failed. Check your configuration.' })
    }
  }

  if (done) {
    return (
      <div className="guest-body">
        <div className="guest-wrap">
          <div className="guest-card">
            <h1>Install Account Management System</h1>
            <div className="notice success">
              Installation complete. Please restart the application, then{' '}
              <a href="/react/#/login">sign in</a>.
            </div>
          </div>
        </div>
      </div>
    )
  }

  return (
    <div className="guest-body">
      <div className="guest-wrap" style={{ maxWidth: 560 }}>
        <div className="guest-card">
          <h1>Install Account Management System</h1>
          <p className="subtle" style={{ marginBottom: 20 }}>
            Set up your database and create the first super-admin account.
          </p>
          <Notice type={msg.type}>{msg.text}</Notice>

          <form onSubmit={handleSubmit} className="grid">
            <h2 style={{ fontSize: '1rem', fontWeight: 600 }}>Application</h2>
            <div>
              <label>App name</label>
              <input name="appName" defaultValue="AMS" required />
            </div>
            <div>
              <label>Organization name</label>
              <input name="organizationName" defaultValue="School of Interns" required />
            </div>
            <div>
              <label>App URL</label>
              <input name="appUrl" placeholder="https://ams.example.com" />
            </div>

            <h2 style={{ fontSize: '1rem', fontWeight: 600, marginTop: 8 }}>Database</h2>
            <div>
              <label>Database driver</label>
              <select name="dbDriver" value={dbDriver} onChange={e => setDbDriver(e.target.value)}>
                <option value="mysql">MySQL / MariaDB</option>
                <option value="sqlite">SQLite</option>
              </select>
            </div>

            {dbDriver === 'mysql' && (
              <>
                <div className="row">
                  <div><label>Host</label><input name="dbHost" defaultValue="127.0.0.1" /></div>
                  <div><label>Port</label><input name="dbPort" defaultValue="3306" /></div>
                </div>
                <div><label>Database name</label><input name="dbName" /></div>
                <div><label>Username</label><input name="dbUser" /></div>
                <div><label>Password</label><input name="dbPassword" type="password" /></div>
              </>
            )}
            {dbDriver === 'sqlite' && (
              <div>
                <label>SQLite file path</label>
                <input name="sqlitePath" placeholder="./storage/ams.db" />
              </div>
            )}

            <h2 style={{ fontSize: '1rem', fontWeight: 600, marginTop: 8 }}>Super-admin account</h2>
            <div><label>Full name</label><input name="adminName" required /></div>
            <div><label>Email</label><input name="adminEmail" type="email" required /></div>
            <div>
              <label>Password (min 10 characters)</label>
              <input name="adminPassword" type="password" required minLength={10} />
            </div>

            <div className="actions">
              <button type="submit">Install</button>
            </div>
          </form>
        </div>
      </div>
    </div>
  )
}
