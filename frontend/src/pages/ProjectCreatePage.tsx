import { useState, useRef } from 'react'
import { useNavigate } from 'react-router-dom'
import Header from '../components/layout/Header'
import { projectApi } from '../api/projectApi'
import { fileApi } from '../api/fileApi'

const ALLOWED_EXTENSIONS = ['txt', 'md', 'pdf']
const MAX_FILE_SIZE = 50 * 1024 * 1024
const MAX_FILES = 50

export default function ProjectCreatePage() {
  const navigate = useNavigate()
  const fileInputRef = useRef<HTMLInputElement>(null)

  const [name, setName] = useState('')
  const [description, setDescription] = useState('')
  const [files, setFiles] = useState<File[]>([])
  const [submitting, setSubmitting] = useState(false)
  const [errors, setErrors] = useState<Record<string, string>>({})

  const addFiles = (newFiles: FileList | null) => {
    if (!newFiles) return
    const valid: File[] = []
    const errs: string[] = []

    Array.from(newFiles).forEach((file) => {
      const ext = file.name.split('.').pop()?.toLowerCase() ?? ''
      if (!ALLOWED_EXTENSIONS.includes(ext)) {
        errs.push(`${file.name}: unsupported type (.${ext})`)
      } else if (file.size > MAX_FILE_SIZE) {
        errs.push(`${file.name}: exceeds 50MB limit`)
      } else {
        valid.push(file)
      }
    })

    if (files.length + valid.length > MAX_FILES) {
      errs.push(`Maximum ${MAX_FILES} files allowed`)
      valid.splice(MAX_FILES - files.length)
    }

    if (errs.length > 0) {
      setErrors((prev) => ({ ...prev, files: errs.join('; ') }))
    } else {
      setErrors((prev) => { const { files: _, ...rest } = prev; return rest })
    }

    setFiles((prev) => [...prev, ...valid])
  }

  const removeFile = (index: number) => {
    setFiles((prev) => prev.filter((_, i) => i !== index))
  }

  const handleSubmit = async () => {
    const newErrors: Record<string, string> = {}
    if (!name.trim()) newErrors.name = 'Project name is required'
    if (!description.trim() && files.length === 0) {
      newErrors.description = 'Provide a description or upload files'
    }

    if (Object.keys(newErrors).length > 0) {
      setErrors(newErrors)
      return
    }

    setSubmitting(true)
    setErrors({})

    try {
      const res = await projectApi.create(name.trim(), description.trim() || undefined)
      const projectId = res.data.data.id

      if (files.length > 0) {
        try {
          await fileApi.upload(projectId, files)
        } catch {
          setErrors({ form: 'Project created but file upload failed. You can retry uploading files.' })
          setSubmitting(false)
          return
        }
      }

      navigate(`/projects/${projectId}/requirements`)
    } catch (err: unknown) {
      const axiosErr = err as { response?: { data?: { message?: string; details?: { fields?: Record<string, string> } } } }
      if (axiosErr.response?.data?.details?.fields) {
        setErrors(axiosErr.response.data.details.fields)
      } else {
        setErrors({ form: axiosErr.response?.data?.message ?? 'Something went wrong' })
      }
    } finally {
      setSubmitting(false)
    }
  }

  const handleDrop = (e: React.DragEvent) => {
    e.preventDefault()
    addFiles(e.dataTransfer.files)
  }

  const formatSize = (bytes: number) => {
    if (bytes < 1024) return `${bytes} B`
    if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`
    return `${(bytes / (1024 * 1024)).toFixed(1)} MB`
  }

  return (
    <div>
      <Header title="New Project" />
      <div className="p-8 max-w-2xl">
        <div className="bg-white rounded-xl border border-gray-200 p-6 space-y-6">
          {errors.form && (
            <div className="p-3 bg-red-50 border border-red-200 rounded-lg text-sm text-red-800">{errors.form}</div>
          )}

          <div>
            <label className="block text-sm font-medium text-gray-700 mb-1">Project Name</label>
            <input
              type="text"
              value={name}
              onChange={(e) => setName(e.target.value)}
              maxLength={255}
              placeholder="My SaaS Platform"
              className="w-full px-4 py-2.5 border border-gray-300 rounded-lg text-sm focus:outline-none focus:ring-2 focus:ring-blue-500 focus:border-transparent"
            />
            {errors.name && <p className="text-xs text-red-600 mt-1">{errors.name}</p>}
          </div>

          <div>
            <label className="block text-sm font-medium text-gray-700 mb-1">Product Description</label>
            <textarea
              value={description}
              onChange={(e) => setDescription(e.target.value)}
              rows={6}
              placeholder="Describe what you want to build in plain English..."
              className="w-full px-4 py-3 border border-gray-300 rounded-lg text-sm resize-none focus:outline-none focus:ring-2 focus:ring-blue-500 focus:border-transparent"
            />
            {errors.description && <p className="text-xs text-red-600 mt-1">{errors.description}</p>}
          </div>

          <div>
            <label className="block text-sm font-medium text-gray-700 mb-1">Upload Files (optional)</label>
            <div
              onDrop={handleDrop}
              onDragOver={(e) => e.preventDefault()}
              onClick={() => fileInputRef.current?.click()}
              className="border-2 border-dashed border-gray-300 rounded-lg p-8 text-center cursor-pointer hover:border-blue-400 hover:bg-blue-50/50 transition-colors"
            >
              <p className="text-sm text-gray-500">Drop files here or click to browse</p>
              <p className="text-xs text-gray-400 mt-1">.txt, .md, .pdf — max 50MB each</p>
            </div>
            <input
              ref={fileInputRef}
              type="file"
              multiple
              accept=".txt,.md,.pdf"
              onChange={(e) => addFiles(e.target.files)}
              className="hidden"
            />
            {errors.files && <p className="text-xs text-red-600 mt-1">{errors.files}</p>}

            {files.length > 0 && (
              <div className="mt-3 space-y-2">
                {files.map((file, i) => (
                  <div key={i} className="flex items-center justify-between px-3 py-2 bg-gray-50 rounded-lg">
                    <div className="text-sm">
                      <span className="text-gray-700">{file.name}</span>
                      <span className="text-gray-400 ml-2">({formatSize(file.size)})</span>
                    </div>
                    <button
                      onClick={(e) => { e.stopPropagation(); removeFile(i) }}
                      className="text-gray-400 hover:text-red-500 text-sm"
                    >
                      ✕
                    </button>
                  </div>
                ))}
              </div>
            )}
          </div>

          <button
            onClick={handleSubmit}
            disabled={submitting}
            className="w-full px-6 py-3 bg-blue-600 text-white rounded-lg font-medium hover:bg-blue-700 disabled:opacity-50 disabled:cursor-not-allowed transition-colors"
          >
            {submitting ? 'Creating Project...' : 'Create Project'}
          </button>
        </div>
      </div>
    </div>
  )
}
