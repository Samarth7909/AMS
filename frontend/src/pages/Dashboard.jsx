import { useEffect, useState } from 'react'
import { fetchJson } from '../api'
import Layout from '../components/Layout'

export default function Dashboard({ user }) {
  const [data, setData] = useState(null)

  useEffect(() => {
    fetchJson('/api/ui/dashboard').then(setData)
  }, [])

  const selfOnly = user?.role === 'user'

  return (
    <Layout user={user}>
      <section className="page-header">
        <div>
          <h1>{selfOnly ? 'My account' : 'Dashboard'}</h1>
          <div className="subtle">{data?.orgName || 'Account Management System'}</div>
        </div>
      </section>

      {selfOnly ? (
        <div className="panel">
          <h2>Your account</h2>
          <table>
            <tbody>
              <tr><th>Name</th><td>{user.fullName}</td></tr>
              <tr><th>Email</th><td>{user.email}</td></tr>
              <tr><th>Role</th><td>{user.role}</td></tr>
              <tr><th>Status</th><td>{user.status}</td></tr>
            </tbody>
          </table>
        </div>
      ) : (
        <>
          <section className="grid three">
            <article className="panel stat-card">
              <div className="stat-value">{data?.totalUsers ?? '—'}</div>
              <div className="stat-label">Total users</div>
            </article>
            <article className="panel stat-card">
              <div className="stat-value">{data?.activeWebhooks ?? '—'}</div>
              <div className="stat-label">Active webhooks</div>
            </article>
            <article className="panel stat-card">
              <div className="stat-value">{data?.appName || 'AMS'}</div>
              <div className="stat-label">System</div>
            </article>
          </section>

          <section className="panel" style={{ marginTop: 18 }}>
            <h2>Recent activity</h2>
            <div className="table-wrap">
              <table>
                <thead>
                  <tr><th>Action</th><th>Entity</th><th>User</th><th>IP</th><th>Time</th></tr>
                </thead>
                <tbody>
                  {data?.recentActivity?.length ? data.recentActivity.map((log, i) => (
                    <tr key={i}>
                      <td>{log.action}</td>
                      <td>{log.entityType}{log.entityId ? ` #${log.entityId}` : ''}</td>
                      <td>{log.userId || '—'}</td>
                      <td>{log.ipAddress}</td>
                      <td>{log.createdAt}</td>
                    </tr>
                  )) : (
                    <tr><td colSpan={5} className="muted">No activity yet.</td></tr>
                  )}
                </tbody>
              </table>
            </div>
          </section>
        </>
      )}
    </Layout>
  )
}
