import { useCallback, useEffect, useMemo, useState } from 'react'
import { clearToken, getToken, login as apiLogin, setToken, TOKEN_KEY } from '../services/api.js'
import { call } from '../pro/api.js'
import { AuthContext } from './AuthContext.js'

const USER_KEY = 'isport_user'

function readStoredUser() {
  try {
    return JSON.parse(localStorage.getItem(USER_KEY))
  } catch {
    return null
  }
}

// Garde l'utilisateur connecté et son token (stockés dans le navigateur)
function AuthProvider({ children }) {
  const [user, setUser] = useState(readStoredUser)
  const [session, setSession] = useState(0)

  useEffect(() => {
    // Une connexion ou déconnexion dans un autre onglet invalide aussi les vues privées ouvertes.
    function sync(event) {
      if (event.key !== null && event.key !== USER_KEY && event.key !== TOKEN_KEY) return
      setUser(getToken() ? readStoredUser() : null)
      setSession(previous => previous + 1)
    }
    window.addEventListener('storage', sync)
    return () => window.removeEventListener('storage', sync)
  }, [])

  useEffect(() => {
    if (!user?.id || !getToken()) return
    let active = true
    call('access').then(({ role }) => {
      if (active) setUser(current => current?.id === user.id ? { ...current, role } : current)
    }).catch(() => {})
    return () => { active = false }
  }, [user?.id, session])

  const openSession = useCallback((data) => {
    setToken(data.token)
    try {
      localStorage.setItem(USER_KEY, JSON.stringify(data.user))
    } catch {
      // stockage indisponible
    }
    setUser(data.user)
    setSession(previous => previous + 1)
  }, [])

  const login = useCallback(async (email, password) => {
    openSession(await apiLogin({ email, password }))
  }, [openSession])

  const logout = useCallback(() => {
    clearToken()
    try {
      localStorage.removeItem(USER_KEY)
    } catch {
      // rien à faire
    }
    setUser(null)
  }, [])

  const updateUser = useCallback((updatedUser) => {
    try {
      localStorage.setItem(USER_KEY, JSON.stringify(updatedUser))
    } catch {
      // stockage indisponible
    }
    setUser(current => ({ ...updatedUser, role: updatedUser.role ?? current?.role }))
  }, [])

  const value = useMemo(
    () => ({ user, login, logout, updateUser, openSession }),
    [user, login, logout, updateUser, openSession],
  )

  return <AuthContext.Provider key={session} value={value}>{children}</AuthContext.Provider>
}

export default AuthProvider
