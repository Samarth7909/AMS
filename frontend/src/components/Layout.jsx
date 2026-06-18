import { useEffect, useRef, useState } from 'react'
import { NavLink, useNavigate } from 'react-router-dom'
import { postForm } from '../api'

export default function Layout({ children, user }) {
  const [open, setOpen] = useState(false)
  const navigate = useNavigate()
  const sidebarRef = useRef()

  useEffect(() => {
    const onKey = (e) => e.key === 'Escape' && setOpen(false)
    document.addEventListener('keydown', onKey)
    return () => document.removeEventListener('keydown', onKey)
  }, [])

  const role = user?.role || ''
  const canSee = (...roles) => roles.includes(role) || role === 'super-admin'

  async function handleLogout(e) {
    e.preventDefault()
    const fd = new FormData()
    await postForm('/logout', fd)
    navigate('/login')
  }

  return (
    <div className="app-shell">
      <header className="mobile-header">
        <button className="drawer-toggle" onClick={() => setOpen(true)}>&#9776;</button>
        <span className="mobile-logo">AMS</span>
      </header>

      {open && <div className="sidebar-overlay open" onClick={() => setOpen(false)} />}

      <nav className={`sidebar${open ? ' open' : ''}`} ref={sidebarRef}>
        <div className="sidebar-head">
          <span className="sidebar-logo">AMS</span>
          <button className="sidebar-close" onClick={() => setOpen(false)}>&times;</button>
        </div>
        <div className="sidebar-body">
          <NavLink to="/dashboard" onClick={() => setOpen(false)}>Dashboard</NavLink>
          {canSee('manager', 'it', 'admin') && (
            <NavLink to="/users" onClick={() => setOpen(false)}>Users</NavLink>
          )}
          {canSee('it', 'admin') && (
            <NavLink to="/webhooks" onClick={() => setOpen(false)}>Webhooks</NavLink>
          )}
          {canSee('admin') && (
            <NavLink to="/provisioning" onClick={() => setOpen(false)}>Provisioning</NavLink>
          )}
          {canSee('admin') && (
            <NavLink to="/settings" onClick={() => setOpen(false)}>Settings</NavLink>
          )}
          {canSee('it', 'admin') && (
            <NavLink to="/documentation" onClick={() => setOpen(false)}>Documentation</NavLink>
          )}
        </div>
        <div className="sidebar-footer">
          <span className="sidebar-user">{user?.email || 'user'}</span>
          <button className="btn-link" onClick={handleLogout}>Sign out</button>
        </div>
      </nav>

      <main className="main-content">
        {children}
      </main>
    </div>
  )
}
