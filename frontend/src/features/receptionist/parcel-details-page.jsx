import { useCallback, useEffect, useRef, useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { ArrowLeft, CalendarDays, Check, Clock3, MapPin, Package, RefreshCw, ShieldCheck, Truck } from 'lucide-react'
import { getApiError } from '../../api/client.js'
import { parcelApi } from '../../api/endpoints.js'
import { useToast } from '../../components/toast-provider.jsx'
import { Button } from '../../components/ui/button.jsx'
import { Card, CardContent, CardHeader } from '../../components/ui/card.jsx'
import { Modal } from '../../components/ui/modal.jsx'
import { StatusBadge } from '../../components/ui/badge.jsx'
import { formatDate } from '../../lib/utils.js'

export function ParcelDetailsPage() {
  const { parcelId } = useParams()
  const toast = useToast()
  const [parcel, setParcel] = useState(null)
  const [history, setHistory] = useState([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const [readyOpen, setReadyOpen] = useState(false)
  const [reason, setReason] = useState('')
  const [actionError, setActionError] = useState('')
  const [saving, setSaving] = useState(false)
  const readyAttempt = useRef(null)

  const load = useCallback(async () => {
    setLoading(true)
    setError('')
    try {
      const [details, events] = await Promise.all([parcelApi.details(parcelId), parcelApi.history(parcelId, 0, 100)])
      setParcel(details)
      setHistory(events.items)
    } catch (requestError) {
      setError(getApiError(requestError))
    } finally {
      setLoading(false)
    }
  }, [parcelId])

  useEffect(() => { load() }, [load])

  const closeReady = useCallback(() => setReadyOpen(false), [])

  async function markReady(event) {
    event.preventDefault()
    const request = { reason: reason.trim() || null }
    const fingerprint = JSON.stringify(request)
    if (!readyAttempt.current || readyAttempt.current.fingerprint !== fingerprint) {
      readyAttempt.current = { fingerprint, key: crypto.randomUUID() }
    }
    setSaving(true)
    setActionError('')
    try {
      await parcelApi.markReady(parcelId, request, readyAttempt.current.key)
      readyAttempt.current = null
      setReadyOpen(false)
      setReason('')
      toast('Parcel marked ready. The backend has queued the student notification.')
      await load()
    } catch (requestError) {
      setActionError(getApiError(requestError))
    } finally {
      setSaving(false)
    }
  }

  return <div className="animate-in">
    <Link to="/receptionist/parcels" className="inline-flex items-center gap-2 text-sm font-semibold text-slate-500 hover:text-indigo-700"><ArrowLeft size={16} /> Back to parcels</Link>
    {error && <div role="alert" className="mt-6 flex flex-col gap-3 rounded-xl border border-rose-200 bg-rose-50 px-4 py-3 text-sm text-rose-700 sm:flex-row sm:items-center sm:justify-between"><span>{error}</span><Button size="sm" variant="secondary" onClick={load}><RefreshCw size={14} /> Retry</Button></div>}
    {loading ? <div className="mt-6 space-y-5"><div className="h-32 animate-pulse rounded-2xl bg-white" /><div className="h-64 animate-pulse rounded-2xl bg-white" /></div>
      : parcel && <>
        <div className="mt-6 flex flex-col justify-between gap-5 lg:flex-row lg:items-end"><div><div className="mb-3 inline-flex items-center gap-2 rounded-full border border-slate-200 bg-white px-3 py-1 text-[11px] font-semibold text-slate-500"><Package size={13} /> Parcel detail</div><h1 className="break-all text-[27px] font-semibold leading-tight tracking-[-0.035em] text-slate-950 sm:text-[34px]">{parcel.trackingCode}</h1><p className="mt-2 break-all text-xs text-slate-400">{parcel.id}</p></div><div className="flex flex-wrap items-center gap-3"><StatusBadge status={parcel.status} />{parcel.status === 'RECEIVED' && <Button onClick={() => { setActionError(''); setReadyOpen(true) }}><Check size={16} /> Mark ready</Button>}{parcel.status === 'AWAITING_PICKUP' && <Button asChild><Link to={`/receptionist/verify?parcelId=${parcel.id}`}><ShieldCheck size={16} /> Verify collection</Link></Button>}</div></div>

        <div className="mt-7 grid gap-6 xl:grid-cols-[minmax(0,1.1fr)_minmax(340px,0.9fr)]">
          <Card><CardHeader><h2 className="text-base font-semibold text-slate-900">Parcel information</h2><p className="mt-1 text-sm text-slate-400">Details recorded by reception.</p></CardHeader><CardContent className="pt-5"><dl className="grid gap-x-6 gap-y-5 sm:grid-cols-2">
            <Detail label="Student UUID" value={parcel.studentId} icon={MapPin} mono />
            <Detail label="Carrier" value={parcel.carrier} icon={Truck} />
            <Detail label="Carrier reference" value={parcel.carrierReference} icon={Package} />
            <Detail label="Received" value={formatDate(parcel.receivedAt)} icon={CalendarDays} />
            <Detail label="Ready at" value={formatDate(parcel.readyAt)} icon={Clock3} />
            <Detail label="Record version" value={parcel.version} icon={RefreshCw} />
          </dl><div className="mt-6 rounded-xl bg-slate-50 p-4"><p className="text-[10px] font-bold uppercase tracking-[0.14em] text-slate-400">Description</p><p className="mt-2 whitespace-pre-wrap text-sm leading-6 text-slate-700">{parcel.description || 'No description provided.'}</p></div></CardContent></Card>
          <Card><CardHeader><div className="flex items-center justify-between"><div><h2 className="text-base font-semibold text-slate-900">Status history</h2><p className="mt-1 text-sm text-slate-400">Changes recorded by Parcel Service.</p></div><span className="rounded-lg bg-slate-50 px-2 py-1 text-xs font-semibold text-slate-500">{history.length}</span></div></CardHeader><CardContent className="pt-5">
            {history.length ? <ol className="space-y-0">{history.map((entry, index) => <li key={entry.id} className="relative flex gap-4 pb-6 last:pb-0"><span className="relative mt-1 flex size-3 shrink-0 items-center justify-center rounded-full bg-indigo-100 ring-4 ring-white"><span className="size-1.5 rounded-full bg-indigo-600" />{index < history.length - 1 && <span className="absolute left-1/2 top-3 h-[calc(100%+12px)] w-px -translate-x-1/2 bg-slate-200" />}</span><div className="min-w-0 flex-1"><div className="flex flex-wrap items-center justify-between gap-2"><p className="text-sm font-semibold text-slate-800">{entry.fromStatus ? `${pretty(entry.fromStatus)} → ${pretty(entry.toStatus)}` : `Parcel ${pretty(entry.toStatus).toLowerCase()}`}</p><time className="text-[11px] text-slate-400">{formatDate(entry.changedAt)}</time></div><div className="mt-1.5 flex flex-wrap gap-x-3 gap-y-1 text-xs text-slate-500"><span>{pretty(entry.source)} event</span><span>Actor {entry.changedBy}</span></div>{entry.reason && <p className="mt-2 text-xs leading-5 text-slate-500">{entry.reason}</p>}</div></li>)}</ol>
              : <p className="py-8 text-center text-sm text-slate-400">No status history was returned.</p>}
          </CardContent></Card>
        </div>
      </>}

    {readyOpen && <Modal title="Mark parcel ready?" description={`This moves ${parcel.trackingCode} from Received to Awaiting pickup and queues the student notification.`} onClose={closeReady} footer={<><Button type="button" variant="secondary" onClick={closeReady} disabled={saving}>Cancel</Button><Button type="submit" form="mark-ready-form" disabled={saving}>{saving ? 'Updating…' : 'Confirm ready'}</Button></>}>
      <form id="mark-ready-form" onSubmit={markReady} className="space-y-4"><div><label htmlFor="readyReason" className="mb-2 block text-sm font-semibold text-slate-700">Optional note</label><textarea id="readyReason" value={reason} onChange={(event) => setReason(event.target.value)} maxLength={1000} rows={3} placeholder="For example, placed in cabinet B" className="w-full resize-y rounded-xl border border-slate-200 px-3.5 py-3 text-sm outline-none focus:border-indigo-500 focus:ring-4 focus:ring-indigo-500/10" /></div>{actionError && <div role="alert" className="rounded-xl border border-rose-200 bg-rose-50 px-3.5 py-3 text-sm text-rose-700">{actionError}</div>}</form>
    </Modal>}
  </div>
}

function Detail({ label, value, icon: Icon, mono }) {
  return <div className="min-w-0"><dt className="flex items-center gap-2 text-xs font-medium text-slate-400"><Icon size={14} />{label}</dt><dd className={`mt-2 break-all text-sm font-medium text-slate-700 ${mono ? 'font-mono text-xs' : ''}`}>{value || '—'}</dd></div>
}

function pretty(value) {
  return value?.replaceAll('_', ' ').toLowerCase().replace(/\b\w/g, (letter) => letter.toUpperCase()) || 'Unknown'
}
