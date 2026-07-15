import { useState, type FormEvent } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { useAuth } from '../auth/AuthContext'
import { ApiClientError } from '../api/client'

export function RegisterPage() {
  const { register } = useAuth()
  const navigate = useNavigate()
  const [name, setName] = useState('')
  const [email, setEmail] = useState('')
  const [phone, setPhone] = useState('')
  const [password, setPassword] = useState('')
  const [error, setError] = useState<string | null>(null)

  const onSubmit = async (e: FormEvent) => {
    e.preventDefault()
    setError(null)
    try {
      await register(name, email, phone, password)
      navigate('/')
    } catch (err) {
      setError(err instanceof ApiClientError ? err.message : 'Something went wrong')
    }
  }

  return (
    <main>
      <h1>Create your Avna Gems account</h1>
      <form onSubmit={onSubmit}>
        <label>Name <input value={name} onChange={e => setName(e.target.value)} required /></label>
        <label>Email <input type="email" value={email} onChange={e => setEmail(e.target.value)} required /></label>
        <label>Phone <input value={phone} onChange={e => setPhone(e.target.value)} pattern="\d{10}" required /></label>
        <label>Password <input type="password" value={password} onChange={e => setPassword(e.target.value)} minLength={8} required /></label>
        {error && <p role="alert">{error}</p>}
        <button type="submit">Create account</button>
      </form>
      <p>Already registered? <Link to="/login">Sign in</Link></p>
    </main>
  )
}
