import { formatHours } from '../../utils/formatEstimate'

interface EstimateTagProps {
  points: number
  humanDevHours?: number
  vibeCodingHours?: number
}

export default function EstimateTag({ points, humanDevHours, vibeCodingHours }: EstimateTagProps) {
  const hasTime = (humanDevHours && humanDevHours > 0) || (vibeCodingHours && vibeCodingHours > 0)

  return (
    <span className="inline-flex items-center gap-1.5 flex-shrink-0">
      <span className="inline-flex items-center px-2 py-0.5 rounded text-xs font-medium bg-indigo-100 text-indigo-700">
        {points} pts
      </span>
      {hasTime && (
        <>
          {humanDevHours && humanDevHours > 0 && (
            <span className="inline-flex items-center px-1.5 py-0.5 rounded text-xs font-medium bg-gray-100 text-gray-600">
              {formatHours(humanDevHours)} dev
            </span>
          )}
          {vibeCodingHours && vibeCodingHours > 0 && (
            <span className="inline-flex items-center px-1.5 py-0.5 rounded text-xs font-medium bg-green-100 text-green-700">
              {formatHours(vibeCodingHours)} vibe
            </span>
          )}
        </>
      )}
    </span>
  )
}
