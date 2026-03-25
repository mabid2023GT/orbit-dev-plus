import { useEffect, useState } from 'react'
import { Outlet, Link } from 'react-router-dom'
import Sidebar from './Sidebar'
import { devToolsApi } from '../../api/devToolsApi'

export default function AppShell() {
  const [claudeEnabled, setClaudeEnabled] = useState(true)

  useEffect(() => {
    devToolsApi.getClaudeToggle()
      .then((res) => setClaudeEnabled(res.data.enabled))
      .catch(() => {})

    const interval = setInterval(() => {
      devToolsApi.getClaudeToggle()
        .then((res) => setClaudeEnabled(res.data.enabled))
        .catch(() => {})
    }, 5000)

    return () => clearInterval(interval)
  }, [])

  return (
    <div className="flex min-h-screen bg-gray-50">
      <Sidebar />
      <main className="flex-1 overflow-auto">
        {!claudeEnabled && (
          <div className="bg-yellow-400 text-yellow-900 text-center text-sm font-medium py-1.5 px-4">
            Claude API is OFF — agent features are disabled.{' '}
            <Link to="/dev" className="underline hover:text-yellow-800">Turn on in Dev Tools</Link>
          </div>
        )}
        <Outlet />
      </main>
    </div>
  )
}
