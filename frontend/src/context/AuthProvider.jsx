import { useCallback, useMemo, useState } from 'react'
import { clearToken, login as apiLogin, setToken } from '../services/api.js'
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

  const login = useCallback(async (email, password) => {
    const data = await apiLogin({ email, password })
    setToken(data.token)
    try {
      localStorage.setItem(USER_KEY, JSON.stringify(data.user))
    } catch {
      // stockage indisponible
    }
    setUser(data.user)
  }, [])

  const logout = useCallback(() => {
    clearToken()
    try {
      localStorage.removeItem(USER_KEY)
    } catch {
      // rien à faire
    }
    setUser(null)
  }, [])

  const value = useMemo(() => ({ user, login, logout }), [user, login, logout])

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
}

export default AuthProvider
