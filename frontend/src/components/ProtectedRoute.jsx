import { Navigate, useLocation } from 'react-router-dom'
import { useAuth } from '../context/useAuth.js'

// Les pages qui demandent d'être connecté passent par ici
function ProtectedRoute({ children }) {
  const { user } = useAuth()
  const {pathname}=useLocation()
  if (!user) {
    return <Navigate to="/login" state={{next:pathname}} replace />
  }
  return children
}

export default ProtectedRoute
