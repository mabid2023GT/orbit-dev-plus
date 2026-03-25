import { useState, useEffect } from 'react'
import { projectApi } from '../../api/projectApi'
import { fileApi } from '../../api/fileApi'
import type { Project, ProjectFile } from '../../types/project'

interface ProjectHeaderProps {
  projectId: string
}

function formatDate(iso: string): string {
  const d = new Date(iso)
  return d.toLocaleDateString('en-US', { year: 'numeric', month: 'short', day: 'numeric' })
}

const DESC_PREVIEW_LINES = 3
const FILES_PREVIEW_COUNT = 5

export default function ProjectHeader({ projectId }: ProjectHeaderProps) {
  const [project, setProject] = useState<Project | null>(null)
  const [files, setFiles] = useState<ProjectFile[]>([])
  const [descExpanded, setDescExpanded] = useState(false)
  const [filesExpanded, setFilesExpanded] = useState(false)

  useEffect(() => {
    projectApi.get(projectId).then((res) => setProject(res.data.data)).catch(() => {})
    projectApi.listFiles(projectId).then((res) => setFiles(res.data.data || [])).catch(() => {})
  }, [projectId])

  if (!project) return null

  const descLines = project.description?.split('\n') ?? []
  const descNeedsCollapse = descLines.length > DESC_PREVIEW_LINES
  const visibleDesc = descExpanded ? project.description : descLines.slice(0, DESC_PREVIEW_LINES).join('\n')
  const filesNeedsCollapse = files.length > FILES_PREVIEW_COUNT
  const visibleFiles = filesExpanded ? files : files.slice(0, FILES_PREVIEW_COUNT)
  const hiddenFilesCount = files.length - FILES_PREVIEW_COUNT

  return (
    <div className="mb-6 p-5 bg-white rounded-xl border border-gray-200">
      {/* Name + dates row */}
      <div className="flex items-start justify-between gap-4 mb-1">
        <h1 className="text-xl font-bold text-gray-900 leading-tight">{project.name}</h1>
        <div className="flex-shrink-0 text-xs text-gray-400 text-right whitespace-nowrap">
          <div>Created {formatDate(project.createdAt)}</div>
          <div>Updated {formatDate(project.updatedAt)}</div>
        </div>
      </div>

      {/* Description */}
      {project.description && (
        <div className="mt-3">
          <p className="text-sm text-gray-600 whitespace-pre-line leading-relaxed">{visibleDesc}</p>
          {descNeedsCollapse && (
            <button
              onClick={() => setDescExpanded(!descExpanded)}
              className="mt-1 text-xs text-blue-600 hover:text-blue-700 font-medium"
            >
              {descExpanded ? 'Show less' : `Show more (${descLines.length} lines)`}
            </button>
          )}
        </div>
      )}

      {/* Files */}
      {files.length > 0 && (
        <div className="mt-3 flex flex-wrap items-center gap-2">
          <span className="text-xs text-gray-400 mr-1">{files.length} file{files.length !== 1 ? 's' : ''}:</span>
          {visibleFiles.map((f) =>
            f.hasStoredFile ? (
              <a
                key={f.id}
                href={fileApi.downloadUrl(projectId, f.id)}
                download={f.filename}
                className="inline-flex items-center px-2 py-0.5 rounded-full text-xs bg-blue-50 text-blue-700 border border-blue-200 hover:bg-blue-100 transition-colors cursor-pointer"
                title={`Download — ${f.contentType} — ${(f.fileSize / 1024).toFixed(0)} KB`}
              >
                {f.filename}
              </a>
            ) : (
              <span
                key={f.id}
                className="inline-flex items-center px-2 py-0.5 rounded-full text-xs bg-gray-100 text-gray-600 border border-gray-200"
                title={`${f.contentType} — ${(f.fileSize / 1024).toFixed(0)} KB`}
              >
                {f.filename}
              </span>
            )
          )}
          {filesNeedsCollapse && !filesExpanded && (
            <button
              onClick={() => setFilesExpanded(true)}
              className="text-xs text-blue-600 hover:text-blue-700 font-medium"
            >
              +{hiddenFilesCount} more
            </button>
          )}
          {filesExpanded && filesNeedsCollapse && (
            <button
              onClick={() => setFilesExpanded(false)}
              className="text-xs text-blue-600 hover:text-blue-700 font-medium"
            >
              Show less
            </button>
          )}
        </div>
      )}
    </div>
  )
}
