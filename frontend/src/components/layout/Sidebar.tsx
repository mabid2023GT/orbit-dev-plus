import { Link, useLocation } from 'react-router-dom'

const navItems = [
  { path: '/', label: 'Dashboard', icon: '/' },
  { path: '/projects', label: 'Projects', icon: '/' },
  { path: '/settings', label: 'Settings', icon: '/' },
  { path: '/dev', label: 'Dev Tools', icon: '/' },
]

export default function Sidebar() {
  const location = useLocation()

  return (
    <aside className="w-64 bg-gray-900 text-white flex flex-col min-h-screen">
      <div className="p-6">
        <h1 className="text-xl font-bold text-blue-400">OrbitDev+</h1>
        <p className="text-xs text-gray-400 mt-1">From idea to production</p>
      </div>

      <nav className="flex-1 px-4">
        {navItems.map((item) => (
          <Link
            key={item.path}
            to={item.path}
            className={`block px-4 py-2.5 rounded-lg mb-1 text-sm transition-colors ${
              location.pathname === item.path
                ? 'bg-blue-600 text-white'
                : 'text-gray-300 hover:bg-gray-800 hover:text-white'
            }`}
          >
            {item.label}
          </Link>
        ))}
      </nav>
    </aside>
  )
}
