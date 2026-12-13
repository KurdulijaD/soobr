import { useState, type SubmitEvent } from 'react'
import { useNavigate } from 'react-router-dom'
import { uploadFile } from './importApi'

export default function UploadPage() {
  const navigate = useNavigate()
  const [file, setFile] = useState<File | null>(null)
  const [uploading, setUploading] = useState(false)
  const [error, setError] = useState<string>()

  async function handleSubmit(event: SubmitEvent<HTMLFormElement>) {
    event.preventDefault()
    if (!file) {
      return
    }
    setUploading(true)
    setError(undefined)
    try {
      const job = await uploadFile(file)
      navigate(`/imports/${job.id}`)
    } catch (e) {
      setError((e as Error).message)
      setUploading(false)
    }
  }

  return (
    <>
      <h1>Import a catalog</h1>
      <div className="card">
        <p>Choose an .xlsx file with the sheets "Area Types", "Categories" and "Performance Types".</p>
        <form className="upload" onSubmit={handleSubmit}>
          <input type="file" accept=".xlsx" onChange={(event) => setFile(event.target.files?.[0] ?? null)} />
          <button type="submit" disabled={!file || uploading}>
            {uploading ? 'Uploading…' : 'Upload'}
          </button>
        </form>
        {error && <p className="alert">{error}</p>}
      </div>
    </>
  )
}
