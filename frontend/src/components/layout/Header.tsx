interface HeaderProps {
  title?: string
  subtitle?: string
}

export default function Header({ title = 'OrbitDev+', subtitle }: HeaderProps) {
  return (
    <header className="h-16 bg-white border-b border-gray-200 flex items-center px-8">
      <div>
        <h2 className="text-lg font-semibold text-gray-900">{title}</h2>
        {subtitle && <p className="text-sm text-gray-500">{subtitle}</p>}
      </div>
    </header>
  )
}
