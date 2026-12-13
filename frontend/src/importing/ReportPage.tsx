import { useEffect, useState } from 'react'
import { useParams } from 'react-router-dom'
import ImportReport from './ImportReport'
import { getImportJob, type ImportJob } from './importApi'

export default function ReportPage() {
  const { id } = useParams()
  const [job, setJob] = useState<ImportJob>()
  const [error, setError] = useState<string>()

  useEffect(() => {
    // Ignores a late answer if the id changed in the meantime.
    let ignore = false
    getImportJob(id!).then(
      (loaded) => {
        if (!ignore) setJob(loaded)
      },
      (e: Error) => {
        if (!ignore) setError(e.message)
      },
    )
    return () => {
      ignore = true
    }
  }, [id])

  return (
    <>
      <h1>Import report</h1>
      {error && <p className="alert">{error}</p>}
      {!error && !job && <p>Loading…</p>}
      {job && <ImportReport job={job} />}
    </>
  )
}
