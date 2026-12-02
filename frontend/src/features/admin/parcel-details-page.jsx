import { useCallback, useEffect, useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { ArrowLeft, CalendarDays, Package, Truck } from 'lucide-react'
import { getApiError } from '../../api/client.js'
import { parcelApi } from '../../api/endpoints.js'
import { Button } from '../../components/ui/button.jsx'
import { Card, CardContent, CardHeader } from '../../components/ui/card.jsx'
import { StatusBadge } from '../../components/ui/badge.jsx'
import { formatDate } from '../../lib/utils.js'

export function AdminParcelDetailsPage() {
  const { parcelId } = useParams()
  const [parcel, setParcel] = useState(null)
  const [history, setHistory] = useState([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')

  const load = useCallback(async () => {
    setLoading(true); setError('')
    try {
      const [details, events] = await Promise.all([parcelApi.details(parcelId), parcelApi.history(parcelId, 0, 100)])
      setParcel(details); setHistory(events.items || [])
    } catch (requestError) { setError(requestError.response?.status === 404 ? 'Parcel not found.' : getApiError(requestError)) }
    finally { setLoading(false) }
  }, [parcelId])

  useEffect(() => { load() }, [load])

  return <div className="animate-in"><Link to="/admin/parcels" className="inline-flex items-center gap-2 text-sm font-semibold text-slate-500 hover:text-indigo-700"><ArrowLeft size={16}/> Back to parcel monitoring</Link>
    {error && <div role="alert" className="mt-6 flex items-center justify-between gap-3 rounded-xl border border-rose-200 bg-rose-50 px-4 py-3 text-sm text-rose-700">{error}<Button size="sm" variant="secondary" onClick={load}>Retry</Button></div>}
    {loading ? <div className="mt-6 space-y-5"><div className="h-32 animate-pulse rounded-2xl bg-white"/><div className="h-64 animate-pulse rounded-2xl bg-white"/></div> : parcel && <>
      <div className="mt-6 flex flex-col justify-between gap-4 sm:flex-row sm:items-end"><div><p className="text-xs font-bold uppercase tracking-[0.15em] text-indigo-600">Parcel record</p><h1 className="mt-1 break-all text-[30px] font-semibold tracking-tight text-slate-950">{parcel.trackingCode}</h1><p className="mt-2 break-all font-mono text-xs text-slate-400">{parcel.id}</p></div><StatusBadge status={parcel.status}/></div>
      <div className="mt-7 grid items-start gap-6 xl:grid-cols-2"><Card><CardHeader><h2 className="text-base font-semibold text-slate-900">Parcel details</h2><p className="mt-1 text-sm text-slate-400">Read-only administration view.</p></CardHeader><CardContent className="pt-5"><dl className="grid gap-5 sm:grid-cols-2"><Field label="Student UUID" value={parcel.studentId}/><Field label="Carrier" value={parcel.carrier} icon={Truck}/><Field label="Carrier reference" value={parcel.carrierReference}/><Field label="Received" value={formatDate(parcel.receivedAt)} icon={CalendarDays}/><Field label="Ready at" value={formatDate(parcel.readyAt)}/></dl><div className="mt-6 rounded-xl bg-slate-50 p-4"><p className="text-[10px] font-bold uppercase tracking-[0.14em] text-slate-400">Description</p><p className="mt-2 whitespace-pre-wrap text-sm leading-6 text-slate-700">{parcel.description || 'No description provided.'}</p></div></CardContent></Card>
      <Card><CardHeader><h2 className="text-base font-semibold text-slate-900">Status history</h2><p className="mt-1 text-sm text-slate-400">{history.length} entries returned by Parcel Service.</p></CardHeader><CardContent className="pt-5">{history.length ? <ol className="space-y-4">{history.map((entry) => <li key={entry.id} className="border-b border-slate-100 pb-4 last:border-0"><div className="flex flex-wrap items-center justify-between gap-2"><p className="text-sm font-semibold text-slate-800">{entry.fromStatus ? `${pretty(entry.fromStatus)} → ` : ''}{pretty(entry.toStatus)}</p><time className="text-xs text-slate-400">{formatDate(entry.changedAt)}</time></div><p className="mt-1 text-xs text-slate-500">{pretty(entry.source)}{entry.changedBy ? ` · Actor ${entry.changedBy}` : ''}</p>{entry.reason && <p className="mt-2 text-xs leading-5 text-slate-500">{entry.reason}</p>}</li>)}</ol> : <p className="py-8 text-center text-sm text-slate-400">No history was returned.</p>}{history.length === 100 && <p className="mt-4 text-xs text-slate-400">Showing the first 100 history entries.</p>}</CardContent></Card></div>
    </>}
  </div>
}

function Field({ label, value, icon: Icon }) { return <div className="flex min-w-0 gap-3">{Icon && <span className="grid size-9 shrink-0 place-items-center rounded-xl bg-slate-50 text-slate-500"><Icon size={16}/></span>}<div className="min-w-0"><dt className="text-xs font-medium text-slate-400">{label}</dt><dd className="mt-1 break-all text-sm font-semibold text-slate-800">{value || '—'}</dd></div></div> }
function pretty(value) { return String(value || 'Unknown').replaceAll('_', ' ').toLowerCase().replace(/\b\w/g, (letter) => letter.toUpperCase()) }
