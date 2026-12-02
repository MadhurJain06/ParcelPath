import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { ArrowRight, Search, X } from 'lucide-react'
import { getApiError } from '../../api/client.js'
import { parcelApi } from '../../api/endpoints.js'
import { ParcelPagination } from '../../components/parcel-pagination.jsx'
import { ParcelTable } from '../../components/parcel-table.jsx'
import { Button } from '../../components/ui/button.jsx'
import { Card } from '../../components/ui/card.jsx'
import { Input } from '../../components/ui/input.jsx'

export function ParcelListPage({ status: fixedStatus, title }) {
  const [parcels, setParcels] = useState(null)
  const [page, setPage] = useState(0)
  const [size, setSize] = useState(10)
  const [status, setStatus] = useState(fixedStatus || '')
  const [search, setSearch] = useState('')
  const [appliedSearch, setAppliedSearch] = useState('')
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const [reload, setReload] = useState(0)

  useEffect(() => {
    let active = true
    setLoading(true)
    setError('')
    const params = { page, size }
    if (fixedStatus || status) params.status = fixedStatus || status
    if (appliedSearch) {
      if (isUuid(appliedSearch)) params.studentId = appliedSearch
      else params.trackingCode = appliedSearch
    }
    parcelApi.list(params).then((data) => {
      if (active) setParcels(data)
    }).catch((requestError) => {
      if (active) setError(getApiError(requestError))
    }).finally(() => { if (active) setLoading(false) })
    return () => { active = false }
  }, [page, size, status, fixedStatus, appliedSearch, reload])

  function submitSearch(event) {
    event.preventDefault()
    setPage(0)
    setAppliedSearch(search.trim())
  }

  function clearSearch() {
    setSearch('')
    setAppliedSearch('')
    setPage(0)
  }

  const heading = title || 'All parcels'
  return <div className="animate-in">
    <div className="flex flex-col justify-between gap-5 sm:flex-row sm:items-end">
      <div><div className="mb-3 inline-flex items-center gap-2 rounded-full border border-slate-200 bg-white px-3 py-1 text-[11px] font-semibold text-slate-500"><span className="size-1.5 rounded-full bg-indigo-500" /> Parcel operations</div><h1 className="text-[30px] font-semibold leading-tight tracking-[-0.035em] text-slate-950 sm:text-[36px]">{heading}</h1><p className="mt-2 max-w-2xl text-sm leading-6 text-slate-500">Review parcel records and open a parcel to inspect its history or update its status.</p></div>
      {!fixedStatus && <Button asChild><Link to="/receptionist/parcels/new">Register parcel <ArrowRight size={16} /></Link></Button>}
    </div>

    <Card className="mt-8 overflow-hidden">
      <form onSubmit={submitSearch} className="flex flex-col gap-3 border-b border-slate-100 p-4 sm:flex-row sm:items-center sm:p-5">
        <div className="relative min-w-0 flex-1"><Search size={16} className="absolute left-3.5 top-1/2 -translate-y-1/2 text-slate-400" /><Input value={search} onChange={(event) => setSearch(event.target.value)} placeholder="Exact tracking code or student UUID" aria-label="Search by tracking code or student UUID" className="h-10 pl-10 pr-10" />{search && <button type="button" aria-label="Clear search" onClick={clearSearch} className="absolute right-3 top-1/2 -translate-y-1/2 text-slate-400 hover:text-slate-700"><X size={15} /></button>}</div>
        {!fixedStatus && <label className="flex h-10 items-center gap-2 rounded-xl border border-slate-200 bg-white px-3 text-xs font-medium text-slate-500">Status
          <select value={status} onChange={(event) => { setStatus(event.target.value); setPage(0) }} className="max-w-44 bg-transparent text-sm font-semibold text-slate-700 outline-none" aria-label="Filter by parcel status">
            <option value="">All statuses</option><option value="RECEIVED">Received</option><option value="AWAITING_PICKUP">Awaiting pickup</option><option value="COLLECTED">Collected</option>
          </select>
        </label>}
        <Button type="submit" variant="secondary" size="sm" className="h-10">Search</Button>
      </form>
      {error && <div role="alert" className="m-4 rounded-xl border border-rose-200 bg-rose-50 px-4 py-3 text-sm text-rose-700">{error} <button className="ml-2 font-semibold underline" onClick={() => setReload((value) => value + 1)}>Retry</button></div>}
      <ParcelTable parcels={parcels?.items || []} loading={loading} emptyTitle={error ? 'Parcel data unavailable' : appliedSearch || status ? 'No matching parcels' : undefined} emptyText={error ? 'Parcel records could not be loaded.' : undefined} />
      {parcels && <ParcelPagination page={parcels.page} size={parcels.size} totalItems={parcels.totalItems} onPageChange={setPage} onSizeChange={(value) => { setSize(value); setPage(0) }} />}
    </Card>
    {appliedSearch && <p className="mt-3 text-xs text-slate-400">Search uses exact matches, as supported by the Parcel Service API. {isUuid(appliedSearch) ? 'Matched against student UUID.' : 'Matched against tracking code.'}</p>}
  </div>
}

function isUuid(value) {
  return /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i.test(value)
}
