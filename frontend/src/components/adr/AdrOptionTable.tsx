import type { AdrOptionDto } from '../../types/adr'

interface AdrOptionTableProps {
  options: AdrOptionDto[]
}

export default function AdrOptionTable({ options }: AdrOptionTableProps) {
  return (
    <div className="overflow-x-auto">
      <table className="w-full text-sm border-collapse">
        <thead>
          <tr className="border-b border-gray-200">
            <th className="text-left py-2 pr-4 text-gray-600 font-medium">Option</th>
            <th className="text-left py-2 pr-4 text-gray-600 font-medium">Pros</th>
            <th className="text-left py-2 pr-4 text-gray-600 font-medium">Cons</th>
          </tr>
        </thead>
        <tbody>
          {options.map((option, i) => (
            <tr key={i} className={`border-b border-gray-100 ${option.recommended ? 'bg-blue-50/50' : ''}`}>
              <td className="py-3 pr-4 align-top whitespace-nowrap">
                <div className="flex items-center gap-2">
                  <span className="font-medium text-gray-800">{option.name}</span>
                  {option.recommended && (
                    <span className="px-1.5 py-0.5 text-xs font-medium bg-blue-100 text-blue-700 rounded">
                      REC
                    </span>
                  )}
                </div>
              </td>
              <td className="py-3 pr-4 align-top">
                <ul className="space-y-1">
                  {option.pros.map((pro, j) => (
                    <li key={j} className="flex items-start gap-1.5">
                      <span className="text-green-500 mt-0.5 shrink-0">+</span>
                      <span className="text-gray-700">{pro}</span>
                    </li>
                  ))}
                </ul>
              </td>
              <td className="py-3 pr-4 align-top">
                <ul className="space-y-1">
                  {option.cons.map((con, j) => (
                    <li key={j} className="flex items-start gap-1.5">
                      <span className="text-red-500 mt-0.5 shrink-0">-</span>
                      <span className="text-gray-700">{con}</span>
                    </li>
                  ))}
                </ul>
              </td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  )
}
