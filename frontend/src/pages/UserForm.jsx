import { useEffect, useState } from 'react'
import { useNavigate, useParams, Link } from 'react-router-dom'
import { api, fetchJson } from '../api'
import Layout from '../components/Layout'
import Notice from '../components/Notice'

const ROLES = ['user', 'manager', 'it', 'admin', 'super-admin']

export default function UserForm({ user }) {
  const { id } = useParams()
  const isEdit = Boolean(id)
  const navigate = useNavigate()
  const [record, setRecord] = useState(null)
  const [error, setError] = useState('')

  useEffect(() => {
    if (isEdit) fetchJson(`/api/v1/users/${id}`).then(d => d && setRecord(d.data))
  }, [id])

  async function handleSubmit(e) {
    e.preventDefault()
    const fd = new FormData(e.target)
    const body = {
      full_name: fd.get('fullName'),
      organization_email: fd.get('organizationEmail'),
      personal_email: fd.get('personalEmail') || null,
      phone: fd.get('phone') || null,
      department: fd.get('department') || null,
      title: fd.get('title') || null,
      employee_id: fd.get('employeeId') || null,
      external_id: fd.get('externalId') || null,
      role: fd.get('role'),
      status: fd.get('status'),
    }
    const pw = fd.get('password')
    if (pw) body.password = pw

    const res = isEdit
      ? await api.put(`/api/v1/users/${id}`, body)
      : await api.post('/api/v1/users', body)

    if (res?.ok) {
      navigate('/users')
    } else {
      const data = await res?.json()
      setError(data?.message || 'Failed to save user.')
    }
  }

  const r = record

  return (
    <Layout user={user}>
      <section className="page-header">
        <div><h1>{isEdit ? 'Edit user' : 'Add user'}</h1></div>
        <div className="actions"><Link to="/users">Back to users</Link></div>
      </section>

      <section className="panel">
        <Notice type="error">{error}</Notice>
        <form onSubmit={handleSubmit} className="grid">
          <div className="row">
            <div>
              <label>Full name *</label>
              <input name="fullName" defaultValue={r?.full_name} required />
            </div>
            <div>
              <label>Organization email *</label>
              <input name="organizationEmail" type="email" defaultValue={r?.organization_email} required />
            </div>
          </div>
          <div className="row">
            <div>
              <label>Personal email</label>
              <input name="personalEmail" type="email" defaultValue={r?.personal_email} />
            </div>
            <div>
              <label>Phone</label>
              <input name="phone" defaultValue={r?.phone} />
            </div>
          </div>
          <div className="row">
            <div>
              <label>Department</label>
              <input name="department" defaultValue={r?.department} />
            </div>
            <div>
              <label>Title</label>
              <input name="title" defaultValue={r?.title} />
            </div>
          </div>
          <div className="row">
            <div>
              <label>Employee ID</label>
              <input name="employeeId" defaultValue={r?.employee_id} />
            </div>
            <div>
              <label>External ID</label>
              <input name="externalId" defaultValue={r?.external_id} />
            </div>
          </div>
          <div className="row">
            <div>
              <label>Role</label>
              <select name="role" defaultValue={r?.role || 'user'}>
                {ROLES.map(ro => <option key={ro} value={ro}>{ro}</option>)}
              </select>
            </div>
            <div>
              <label>Status</label>
              <select name="status" defaultValue={r?.status || 'active'}>
                <option value="active">Active</option>
                <option value="inactive">Inactive</option>
                <option value="suspended">Suspended</option>
              </select>
            </div>
          </div>
          <div>
            <label>{isEdit ? 'New password (leave blank to keep current)' : 'Password (min 10 characters) *'}</label>
            <input name="password" type="password" required={!isEdit} minLength={10} />
          </div>
          <div className="actions">
            <button type="submit">{isEdit ? 'Save changes' : 'Create user'}</button>
            <Link to="/users">Cancel</Link>
          </div>
        </form>
      </section>
    </Layout>
  )
}
