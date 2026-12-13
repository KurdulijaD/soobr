import { useEffect, useState } from 'react'
import { useNavigate, useParams } from 'react-router-dom'
import { commitImport, getImportJob, type ImportJob, type Issue } from './api'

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

export function ImportReport({ job }: { job: ImportJob }) {
  const navigate = useNavigate()
  const [confirming, setConfirming] = useState(false)
  const [importing, setImporting] = useState(false)
  const [error, setError] = useState<string>()
  const { summary } = job
  const notShown = summary.errors + summary.warnings - job.issues.length

  async function handleImport() {
    setImporting(true)
    setError(undefined)
    try {
      await commitImport(job.id)
      navigate('/catalog')
    } catch (e) {
      setError((e as Error).message)
      setImporting(false)
    }
  }

  return (
    <>
      <div className="card">
        <strong>{job.fileName}</strong> <span className={`chip ${job.status.toLowerCase()}`}>{job.status}</span>
        <dl className="summary">
          <div>
            <dt>Area types</dt>
            <dd>{summary.areaTypes}</dd>
          </div>
          <div>
            <dt>Categories</dt>
            <dd>{summary.categories}</dd>
          </div>
          <div>
            <dt>Performance types</dt>
            <dd>{summary.performanceTypes}</dd>
          </div>
          <div>
            <dt>Errors</dt>
            <dd>{summary.errors}</dd>
          </div>
          <div>
            <dt>Warnings</dt>
            <dd>{summary.warnings}</dd>
          </div>
        </dl>
      </div>
      <div className="card">
        {job.issues.length === 0 ? (
          <p>No problems found.</p>
        ) : (
          <table>
            <thead>
              <tr>
                <th>Cell</th>
                <th>Severity</th>
                <th>Message</th>
              </tr>
            </thead>
            <tbody>
              {job.issues.map((issue, index) => (
                <tr key={index}>
                  <td>{cell(issue)}</td>
                  <td>
                    <span className={`chip ${issue.severity.toLowerCase()}`}>{issue.severity}</span>
                  </td>
                  <td>{issue.message}</td>
                </tr>
              ))}
            </tbody>
          </table>
        )}
        {notShown > 0 && <p className="muted">and {notShown} more</p>}
      </div>
      {job.status === 'INVALID' && <p>Fix the errors in the file and upload it again.</p>}
      {confirming ? (
        <div className="card confirm">
          <p>
            This replaces the current catalog with {summary.areaTypes} area types, {summary.categories} categories
            and {summary.performanceTypes} performance types.
          </p>
          <button type="button" disabled={importing} onClick={handleImport}>
            {importing ? 'Importing…' : 'Replace catalog'}
          </button>
          {/* The Import button is gone now, so focus moves here instead of being lost. */}
          <button
            type="button"
            className="secondary"
            disabled={importing}
            autoFocus
            onClick={() => setConfirming(false)}
          >
            Cancel
          </button>
        </div>
      ) : (
        <button type="button" disabled={job.status !== 'VALID'} onClick={() => setConfirming(true)}>
          Import
        </button>
      )}
      {error && <p className="alert">{error}</p>}
    </>
  )
}

function cell({ sheet, row, column }: Issue) {
  if (sheet === null) {
    return '—'
  }
  if (row === null) {
    return sheet
  }
  return column === null ? `${sheet} row ${row}` : `${sheet} ${column}${row}`
}
