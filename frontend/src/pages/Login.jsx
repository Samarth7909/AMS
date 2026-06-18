import { useState } from 'react'
import { useNavigate } from 'react-router-dom'
import Notice from '../components/Notice'

export default function Login({ onLogin }) {
  const [error, setError] = useState('')
  const navigate = useNavigate()

  async function handleSubmit(e) {
    e.preventDefault()
    const fd = new FormData(e.target)
    const res = await fetch('/login', {
      method: 'POST',
      credentials: 'include',
      body: fd,
    })
    if (res.ok || res.redirected) {
      await onLogin()
      navigate('/dashboard')
    } else {
      setError('The provided credentials do not match an active account.')
    }
  }

  return (
    <div className="guest-body">
      <div className="guest-wrap">
        <div className="guest-card">
          <h1>Sign in</h1>
          <Notice type="error">{error}</Notice>
          <form onSubmit={handleSubmit} className="grid">
            <div>
              <label htmlFor="username">Email</label>
              <input id="username" name="username" type="email" autoComplete="email" required autoFocus />
            </div>
            <div>
              <label htmlFor="password">Password</label>
              <input id="password" name="password" type="password" autoComplete="current-password" required />
            </div>
            <div className="actions">
              <button type="submit">Sign in</button>
            </div>
          </form>
        </div>
      </div>
    </div>
  )
}
