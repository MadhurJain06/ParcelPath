import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { ArrowUpRight, Search, X } from 'lucide-react'
import { getApiError } from '../../api/client.js'
import { parcelApi } from '../../api/endpoints.js'
import { ParcelPagination } from '../../components/parcel-pagination.jsx'
import { Button } from '../../components/ui/button.jsx'
import { Card } from '../../components/ui/card.jsx'
import { Input } from '../../components/ui/input.jsx'
import { StatusBadge } from '../../components/ui/badge.jsx'
import { formatDate } from '../../lib/utils.js'

export function AdminParcelMonitoringPage() {
  const [page, setPage] = useState(0)
  const [size, setSize] = useState(10)
  const [status, setStatus] = useState('')
  const [search, setSearch] = useState('')
  const [appliedSearch, setAppliedSearch] = useState('')
  const [data, setData] = useState(null)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const [reload, setReload] = useState(0)

  useEffect(() => {
    let active = true
    setLoading(true); setError(''); setData(null)
    const params = { page, size }
    if (status) params.status = status
    if (appliedSearch) {
      if (isUuid(appliedSearch)) params.studentId = appliedSearch
      else params.trackingCode = appliedSearch
    }
    parcelApi.list(params).then(async (result) => {
      const detailResults = await Promise.allSettled(result.items.map((parcel) => parcelApi.details(parcel.id)))
      const items = result.items.map((parcel, index) => detailResults[index].status === 'fulfilled'
        ? { ...parcel, ...detailResults[index].value }
        : parcel)
      if (active) setData({ ...result, items })
    })
      .catch((requestError) => { if (active) setError(getApiError(requestError)) })
      .finally(() => { if (active) setLoading(false) })
    return () => { active = false }
  }, [page, size, status, appliedSearch, reload])

  function submit(event) { event.preventDefault(); setPage(0); setAppliedSearch(search.trim()) }
  function clear() { setSearch(''); setAppliedSearch(''); setPage(0) }

  return <div className="animate-in">
    <div><p className="text-xs font-bold uppercase tracking-[0.15em] text-indigo-600">Operations visibility</p><h1 className="mt-1 text-[30px] font-semibold tracking-tight text-slate-950">Parcel monitoring</h1><p className="mt-2 max-w-2xl text-sm leading-6 text-slate-500">Search and inspect parcel records. Lifecycle actions remain with the approved Receptionist workflow.</p></div>
    <Card className="mt-7 overflow-hidden"><form onSubmit={submit} className="flex flex-col gap-3 border-b border-slate-100 p-4 sm:flex-row sm:items-center sm:p-5"><div className="relative min-w-0 flex-1"><Search size={16} className="absolute left-3.5 top-1/2 -translate-y-1/2 text-slate-400"/><Input value={search} onChange={(event) => setSearch(event.target.value)} placeholder="Tracking code or student UUID" aria-label="Search parcels" className="h-10 pl-10 pr-10"/>{search && <button type="button" onClick={clear} aria-label="Clear search" className="absolute right-3 top-1/2 -translate-y-1/2 text-slate-400 hover:text-slate-700"><X size={15}/></button>}</div>
      <label className="flex h-10 items-center gap-2 rounded-xl border border-slate-200 bg-white px-3 text-xs font-medium text-slate-500">Status<select value={status} onChange={(event) => { setStatus(event.target.value); setPage(0) }} aria-label="Filter parcels by status" className="max-w-44 bg-transparent text-sm font-semibold text-slate-700 outline-none"><option value="">All statuses</option><option value="RECEIVED">Received</option><option value="AWAITING_PICKUP">Awaiting pickup</option><option value="COLLECTED">Collected</option></select></label><Button type="submit" variant="secondary" size="sm" className="h-10">Search</Button>
    </form>
    {error && <div role="alert" className="m-4 flex flex-wrap items-center justify-between gap-3 rounded-xl border border-rose-200 bg-rose-50 px-4 py-3 text-sm text-rose-700"><span>{error}</span><Button size="sm" variant="secondary" onClick={() => setReload((value) => value + 1)}>Retry</Button></div>}
    {loading ? <div className="space-y-3 p-5">{[1,2,3,4].map((key) => <div key={key} className="h-14 animate-pulse rounded-xl bg-slate-50"/>)}</div>
      : data?.items.length ? <><div className="grid grid-cols-[minmax(0,1fr)_auto] border-b border-slate-100 px-5 py-3 text-[10px] font-bold uppercase tracking-[0.13em] text-slate-400 sm:grid-cols-[1.1fr_1.2fr_0.8fr_0.8fr_auto_auto] sm:px-6"><span>Parcel</span><span className="hidden sm:block">Student UUID</span><span className="hidden sm:block">Carrier</span><span className="hidden sm:block">Received</span><span>Status</span><span/></div><div className="divide-y divide-slate-100">{data.items.map((parcel) => <Link key={parcel.id} to={`/admin/parcels/${parcel.id}`} className="grid grid-cols-[minmax(0,1fr)_auto] items-center gap-3 px-5 py-4 transition hover:bg-indigo-50/50 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-inset focus-visible:ring-indigo-500 sm:grid-cols-[1.1fr_1.2fr_0.8fr_0.8fr_auto_auto] sm:px-6"><div className="min-w-0"><p className="truncate text-sm font-semibold text-slate-800">{parcel.trackingCode}</p><p className="mt-1 truncate font-mono text-[10px] text-slate-400">{parcel.id}</p><p className="mt-1 text-xs text-slate-400 sm:hidden">{formatDate(parcel.receivedAt)}</p></div><span className="hidden truncate font-mono text-xs text-slate-500 sm:block">{parcel.studentId || '—'}</span><span className="hidden truncate text-sm text-slate-500 sm:block">{parcel.carrier || '—'}</span><span className="hidden text-sm text-slate-500 sm:block">{formatDate(parcel.receivedAt)}</span><StatusBadge status={parcel.status}/><ArrowUpRight size={16} className="justify-self-end text-slate-400"/></Link>)}</div></>
      : <div className="px-5 py-14 text-center"><p className="text-sm font-semibold text-slate-800">{error ? 'Parcel data unavailable' : appliedSearch || status ? 'No matching parcels' : 'No parcel records returned'}</p><p className="mt-1 text-sm text-slate-400">{error ? 'Parcel Service could not return the requested records.' : 'Try another tracking code, student UUID, or status filter.'}</p></div>}
    {data && <ParcelPagination page={data.page} size={data.size} totalItems={data.totalItems} onPageChange={setPage} onSizeChange={(value) => { setSize(value); setPage(0) }}/>}
    </Card>
    {appliedSearch && <p className="mt-3 text-xs text-slate-400">Search uses exact matches: {isUuid(appliedSearch) ? 'student UUID.' : 'tracking code.'}</p>}
  </div>
}

function isUuid(value) { return /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i.test(value) }
