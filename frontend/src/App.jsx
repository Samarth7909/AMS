import { useEffect, useState } from 'react'
import { HashRouter, Routes, Route, Navigate } from 'react-router-dom'
import { fetchJson } from './api'
import './app.css'

import Login from './pages/Login'
import Install from './pages/Install'
import Dashboard from './pages/Dashboard'
import Users from './pages/Users'
import UserForm from './pages/UserForm'
import Settings from './pages/Settings'
import Webhooks from './pages/Webhooks'
import Provisioning from './pages/Provisioning'

function RequireAuth({ user, children }) {
  if (user === undefined) return <div className="spinner">Loading…</div>
  if (!user) return <Navigate to="/login" replace />
  return children
}

export default function App() {
  const [user, setUser] = useState(undefined)

  async function loadUser() {
    const data = await fetchJson('/api/ui/me')
    setUser(data?.user || null)
  }

  useEffect(() => { loadUser() }, [])

  return (
    <HashRouter>
      <Routes>
        <Route path="/install" element={<Install />} />
        <Route path="/login" element={<Login onLogin={loadUser} />} />
        <Route path="/dashboard" element={
          <RequireAuth user={user}>
            <Dashboard user={user} />
          </RequireAuth>
        } />
        <Route path="/users" element={
          <RequireAuth user={user}>
            <Users user={user} />
          </RequireAuth>
        } />
        <Route path="/users/create" element={
          <RequireAuth user={user}>
            <UserForm user={user} />
          </RequireAuth>
        } />
        <Route path="/users/:id/edit" element={
          <RequireAuth user={user}>
            <UserForm user={user} />
          </RequireAuth>
        } />
        <Route path="/settings" element={
          <RequireAuth user={user}>
            <Settings user={user} />
          </RequireAuth>
        } />
        <Route path="/webhooks" element={
          <RequireAuth user={user}>
            <Webhooks user={user} />
          </RequireAuth>
        } />
        <Route path="/provisioning" element={
          <RequireAuth user={user}>
            <Provisioning user={user} />
          </RequireAuth>
        } />
        <Route path="*" element={<Navigate to="/dashboard" replace />} />
      </Routes>
    </HashRouter>
  )
}
