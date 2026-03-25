interface DisconnectDialogProps {
  open: boolean
  onConfirm: () => void
  onCancel: () => void
}

export default function DisconnectDialog({ open, onConfirm, onCancel }: DisconnectDialogProps) {
  if (!open) return null

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/40">
      <div className="bg-white rounded-xl shadow-xl p-6 max-w-md w-full mx-4">
        <h3 className="text-lg font-semibold text-gray-900 mb-2">Disconnect API Key?</h3>
        <p className="text-sm text-gray-600 mb-6">
          Are you sure you want to disconnect this API key? All agent operations will stop working
          until a key is connected.
        </p>
        <div className="flex justify-end gap-3">
          <button
            onClick={onCancel}
            className="px-4 py-2 text-sm font-medium text-gray-700 border border-gray-300 rounded-lg hover:bg-gray-50 transition-colors"
          >
            Cancel
          </button>
          <button
            onClick={onConfirm}
            className="px-4 py-2 text-sm font-medium text-white bg-red-600 rounded-lg hover:bg-red-700 transition-colors"
          >
            Disconnect
          </button>
        </div>
      </div>
    </div>
  )
}
