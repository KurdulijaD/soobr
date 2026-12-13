import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { getAreaTypes, type AreaType, type CleaningSchedule } from './catalogApi'

export default function CatalogPage() {
  const [areaTypes, setAreaTypes] = useState<AreaType[]>()
  const [error, setError] = useState<string>()

  useEffect(() => {
    getAreaTypes().then(setAreaTypes, (e: Error) => setError(e.message))
  }, [])

  return (
    <>
      <h1>Catalog</h1>
      {error && <p className="alert">{error}</p>}
      {!error && !areaTypes && <p>Loading…</p>}
      {areaTypes?.length === 0 && (
        <p>
          Nothing imported yet. <Link to="/import">Import a file</Link> to fill the catalog.
        </p>
      )}
      {areaTypes && areaTypes.length > 0 && (
        <div className="card">
          <div className="area-head">
            <span>Area type</span>
            <span>Categories</span>
          </div>
          {areaTypes.map((areaType) => (
            <details key={areaType.id} className="area-type">
              <summary>
                <strong>{areaType.name}</strong>
                <span>
                  {areaType.categories.length === 0 && <span className="muted">No categories</span>}
                  {areaType.categories.map((category) => (
                    <span key={category.id} className="chip">
                      {category.name}
                    </span>
                  ))}
                </span>
              </summary>
              {areaType.categories.map((category) => (
                <section key={category.id} className="category">
                  <h3>
                    {category.name} {category.code && <span className="muted">{category.code}</span>}
                  </h3>
                  {category.performanceTypes.length === 0 && <p className="muted">No performance types.</p>}
                  {category.performanceTypes.map((performanceType) => (
                    <div key={performanceType.id} className={performanceType.active ? 'task' : 'task inactive'}>
                      <span
                        role="img"
                        aria-label={performanceType.active ? 'Active' : 'Inactive'}
                        className={performanceType.active ? 'switch on' : 'switch'}
                      />
                      <span>{performanceType.name}</span>
                      <span>{schedule(performanceType.cleaningSchedule)}</span>
                      <span>
                        {performanceType.estimatedDurationMinutes === null
                          ? '—'
                          : `${performanceType.estimatedDurationMinutes} min`}
                      </span>
                    </div>
                  ))}
                </section>
              ))}
            </details>
          ))}
        </div>
      )}
    </>
  )
}

function schedule(value: CleaningSchedule | null) {
  return value === null ? '—' : value.charAt(0) + value.slice(1).toLowerCase()
}
