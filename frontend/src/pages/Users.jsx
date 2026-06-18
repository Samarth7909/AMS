import { useEffect, useState } from 'react'
import { Link, useSearchParams } from 'react-router-dom'
import { api, fetchJson } from '../api'
import Layout from '../components/Layout'
import Notice from '../components/Notice'

export default function Users({ user }) {
  const [users, setUsers] = useState([])
  const [msg, setMsg] = useState({ type: '', text: '' })
  const [searchParams, setSearchParams] = useSearchParams()
  const q = searchParams.get('q') || ''

  async function load(query) {
    const data = await fetchJson(`/api/v1/users${query ? `?q=${encodeURIComponent(query)}` : ''}`)
    setUsers(data?.data || [])
  }

  useEffect(() => { load(q) }, [q])

  function handleSearch(e) {
    e.preventDefault()
    const val = new FormData(e.target).get('q')
    setSearchParams(val ? { q: val } : {})
  }

  async function handleDelete(id) {
    if (!confirm('Delete this user?')) return
    const res = await api.delete(`/api/v1/users/${id}`)
    if (res?.ok) {
      setMsg({ type: 'success', text: 'User deleted.' })
      load(q)
    } else {
      setMsg({ type: 'error', text: 'Failed to delete user.' })
    }
  }

  return (
    <Layout user={user}>
      <section className="page-header">
        <div>
          <h1>Users</h1>
          <div className="subtle">Manage organization accounts.</div>
        </div>
        <div className="actions">
          <Link to="/users/create" className="btn">Add user</Link>
        </div>
      </section>

      <Notice type={msg.type}>{msg.text}</Notice>

      <section className="panel">
        <form onSubmit={handleSearch} className="search-row">
          <input name="q" defaultValue={q} placeholder="Search users…" />
          <button type="submit">Search</button>
          {q && <button type="button" onClick={() => setSearchParams({})}>Clear</button>}
        </form>
        <div className="table-wrap">
          <table>
            <thead>
              <tr>
                <th>Name</th><th>Email</th><th>Role</th><th>Status</th>
                <th>Department</th><th>Created</th><th></th>
              </tr>
            </thead>
            <tbody>
              {users.length ? users.map(u => (
                <tr key={u.id}>
                  <td>{u.full_name}</td>
                  <td>{u.organization_email}</td>
                  <td><span className="badge">{u.role}</span></td>
                  <td>
                    <span className={`badge ${u.status === 'active' ? 'badge-green' : 'badge-red'}`}>
                      {u.status}
                    </span>
                  </td>
                  <td>{u.department || '—'}</td>
                  <td>{u.created_at}</td>
                  <td className="actions">
                    <Link to={`/users/${u.id}/edit`}>Edit</Link>
                    <button className="btn-danger" onClick={() => handleDelete(u.id)}>Delete</button>
                  </td>
                </tr>
              )) : (
                <tr><td colSpan={7} className="muted">No users found.</td></tr>
              )}
            </tbody>
          </table>
        </div>
      </section>
    </Layout>
  )
}
