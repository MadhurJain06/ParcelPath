import { useCallback, useEffect, useRef, useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { ArrowLeft, CalendarDays, Clock3, Package, RefreshCw, Truck } from 'lucide-react'
import { getApiError } from '../../api/client.js'
import { parcelApi } from '../../api/endpoints.js'
import { Button } from '../../components/ui/button.jsx'
import { Card, CardContent, CardHeader } from '../../components/ui/card.jsx'
import { StatusBadge } from '../../components/ui/badge.jsx'
import { formatDate } from '../../lib/utils.js'

const MAX_HISTORY_PAGE_SIZE = 100
const RESEND_COOLDOWN_SECONDS = 30

export function StudentParcelDetailsPage() {
  const { parcelId } = useParams()
  const [parcel, setParcel] = useState(null)
  const [history, setHistory] = useState([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const [otp, setOtp] = useState(null)
  const [otpError, setOtpError] = useState('')
  const [requesting, setRequesting] = useState(false)
  const [cooldownUntil, setCooldownUntil] = useState(0)
  const [cooldownRemaining, setCooldownRemaining] = useState(0)
  const attempt = useRef(null)

  useEffect(() => {
    setOtp(null)
    setOtpError('')
    setCooldownUntil(0)
    setCooldownRemaining(0)
    attempt.current = null
  }, [parcelId])

  const load = useCallback(async () => {
    setLoading(true)
    setError('')
    try {
      const [details, events] = await Promise.all([
        parcelApi.details(parcelId),
        parcelApi.history(parcelId, 0, MAX_HISTORY_PAGE_SIZE),
      ])
      setParcel(details)
      setHistory(events.items || [])
    } catch (requestError) {
      setError(requestError.response?.status === 404
        ? 'This parcel could not be found or is not available to your account.'
        : getApiError(requestError))
    } finally {
      setLoading(false)
    }
  }, [parcelId])

  useEffect(() => { load() }, [load])

  useEffect(() => {
    if (!cooldownUntil) return undefined
    const update = () => {
      const remaining = Math.max(0, Math.ceil((cooldownUntil - Date.now()) / 1000))
      setCooldownRemaining(remaining)
      if (!remaining) setCooldownUntil(0)
    }
    update()
    const timer = window.setInterval(update, 1000)
    return () => window.clearInterval(timer)
  }, [cooldownUntil])

  async function requestOtp() {
    if (requesting || !parcel || parcel.status !== 'AWAITING_PICKUP' || cooldownRemaining > 0) return
    if (!attempt.current) attempt.current = { key: crypto.randomUUID() }
    setRequesting(true)
    setOtpError('')
    try {
      const issued = await parcelApi.requestPickupOtp(parcel.id, attempt.current.key)
      attempt.current = null
      setOtp(issued)
      setCooldownUntil(Date.now() + RESEND_COOLDOWN_SECONDS * 1000)
    } catch (requestError) {
      if (requestError.response?.status === 429) {
        const retryAfter = Number(requestError.response.headers?.['retry-after'])
        const seconds = Number.isFinite(retryAfter) && retryAfter > 0 ? retryAfter : RESEND_COOLDOWN_SECONDS
        attempt.current = null
        setCooldownUntil(Date.now() + seconds * 1000)
        setOtpError(`Please wait ${seconds} seconds before requesting a replacement code.`)
      } else {
        // Keep the same key so a retry safely replays an ambiguous request.
        setOtpError(getApiError(requestError))
      }
    } finally {
      setRequesting(false)
    }
  }

  return <div className="animate-in">
    <Link to="/student" className="inline-flex items-center gap-2 text-sm font-semibold text-slate-500 hover:text-indigo-700 focus-visible:rounded focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-indigo-500"><ArrowLeft size={16} /> Back to dashboard</Link>

    {error && <div role="alert" className="mt-6 flex flex-col gap-3 rounded-xl border border-rose-200 bg-rose-50 px-4 py-3 text-sm text-rose-700 sm:flex-row sm:items-center sm:justify-between"><span>{error}</span><Button size="sm" variant="secondary" onClick={load}><RefreshCw size={14} /> Retry</Button></div>}
    {loading ? <div className="mt-6 space-y-5"><div className="h-28 animate-pulse rounded-2xl bg-white"/><div className="h-64 animate-pulse rounded-2xl bg-white"/></div>
      : parcel && <>
        <div className="mt-6 flex flex-col justify-between gap-4 sm:flex-row sm:items-end">
          <div><div className="mb-3 inline-flex items-center gap-2 rounded-full border border-slate-200 bg-white px-3 py-1 text-[11px] font-semibold text-slate-500"><Package size={13}/> Parcel details</div><h1 className="break-all text-[27px] font-semibold leading-tight tracking-[-0.035em] text-slate-950 sm:text-[34px]">{parcel.trackingCode}</h1><p className="mt-2 break-all text-xs text-slate-400">Parcel ID: {parcel.id}</p></div>
          <StatusBadge status={parcel.status}/>
        </div>

        <div className="mt-7 grid items-start gap-6 xl:grid-cols-[minmax(0,1.1fr)_minmax(300px,0.9fr)]">
          <div className="space-y-6">
            <Card><CardHeader><h2 className="text-base font-semibold text-slate-900">Parcel information</h2><p className="mt-1 text-sm text-slate-400">Details recorded by campus reception.</p></CardHeader><CardContent className="pt-5"><dl className="grid gap-x-6 gap-y-5 sm:grid-cols-2">
              <Detail label="Carrier" value={parcel.carrier} icon={Truck}/><Detail label="Carrier reference" value={parcel.carrierReference} icon={Package}/><Detail label="Received" value={formatDate(parcel.receivedAt)} icon={CalendarDays}/>
            </dl><div className="mt-6 rounded-xl bg-slate-50 p-4"><p className="text-[10px] font-bold uppercase tracking-[0.14em] text-slate-400">Description</p><p className="mt-2 whitespace-pre-wrap text-sm leading-6 text-slate-700">{parcel.description || 'No description provided.'}</p></div></CardContent></Card>

            <Card><CardHeader><div className="flex items-center justify-between"><div><h2 className="text-base font-semibold text-slate-900">Status history</h2><p className="mt-1 text-sm text-slate-400">Updates recorded for this parcel.</p></div><span className="rounded-lg bg-slate-50 px-2 py-1 text-xs font-semibold text-slate-500">{history.length}</span></div></CardHeader><CardContent className="pt-5">
              {history.length ? <ol className="space-y-0">{history.map((entry, index) => <li key={entry.id} className="relative flex gap-4 pb-6 last:pb-0"><span className="relative mt-1 flex size-3 shrink-0 items-center justify-center rounded-full bg-indigo-100 ring-4 ring-white"><span className="size-1.5 rounded-full bg-indigo-600"/>{index < history.length - 1 && <span className="absolute left-1/2 top-3 h-[calc(100%+12px)] w-px -translate-x-1/2 bg-slate-200"/>}</span><div className="min-w-0 flex-1"><div className="flex flex-wrap items-center justify-between gap-2"><p className="text-sm font-semibold text-slate-800">{entry.fromStatus ? `${pretty(entry.fromStatus)} → ${pretty(entry.toStatus)}` : `Parcel ${pretty(entry.toStatus).toLowerCase()}`}</p><time className="text-[11px] text-slate-400">{formatDate(entry.changedAt)}</time></div>{entry.reason && <p className="mt-2 text-xs leading-5 text-slate-500">{entry.reason}</p>}</div></li>)}</ol>
                : <p className="py-8 text-center text-sm text-slate-400">No status history was returned.</p>}
              {history.length === MAX_HISTORY_PAGE_SIZE && <p className="mt-5 text-xs text-slate-400">Showing the first 100 history entries.</p>}
            </CardContent></Card>
          </div>

          <PickupOtpCard parcel={parcel} otp={otp} otpError={otpError} requesting={requesting} cooldownRemaining={cooldownRemaining} onRequest={requestOtp}/>
        </div>
      </>}
  </div>
}

function PickupOtpCard({ parcel, otp, otpError, requesting, cooldownRemaining, onRequest }) {
  return <Card className="border-indigo-100 xl:sticky xl:top-24">
    <CardHeader><div className="flex size-10 items-center justify-center rounded-xl bg-indigo-50 text-indigo-600"><Clock3 size={19}/></div><h2 className="mt-4 text-base font-semibold text-slate-900">Pickup code</h2><p className="mt-1 text-sm leading-6 text-slate-500">{parcel.status === 'AWAITING_PICKUP' ? 'Request a one-time code to share with the receptionist at the counter.' : parcel.status === 'RECEIVED' ? 'This parcel has arrived, but reception has not marked it ready for pickup yet.' : 'This parcel has been collected.'}</p></CardHeader>
    <CardContent className="pt-5">
      {parcel.status === 'AWAITING_PICKUP' && <>
        {otp && <div className="mb-5 rounded-2xl border border-indigo-100 bg-indigo-50/70 p-5 text-center"><p className="text-xs font-semibold uppercase tracking-[0.14em] text-indigo-700">Your pickup OTP</p><p className="my-3 font-mono text-4xl font-bold tracking-[0.22em] text-slate-950" aria-label={`Pickup OTP ${otp.otp}`}>{otp.otp}</p><p className="text-xs text-slate-600">Expires {formatDateTime(otp.expiresAt)}</p><p className="mt-3 text-xs leading-5 text-indigo-800">Share this code with the receptionist to collect your parcel.</p></div>}
        {otpError && <div role="alert" className="mb-4 rounded-xl border border-rose-200 bg-rose-50 px-3.5 py-3 text-sm text-rose-700">{otpError}</div>}
        <Button className="w-full" onClick={onRequest} disabled={requesting || cooldownRemaining > 0}>{requesting ? 'Requesting code…' : cooldownRemaining > 0 ? `Request replacement in ${cooldownRemaining}s` : otp ? 'Request replacement code' : 'Request Pickup OTP'}</Button>
        <p className="mt-3 text-center text-xs leading-5 text-slate-400">The code expires after five minutes. Replacements follow the 30-second cooldown.</p>
      </>}
      {parcel.status === 'RECEIVED' && <div className="rounded-xl bg-amber-50 px-4 py-3 text-sm leading-6 text-amber-800">You can request a pickup code after reception updates the parcel to <strong>Awaiting pickup</strong>.</div>}
      {parcel.status === 'COLLECTED' && <div className="rounded-xl bg-emerald-50 px-4 py-3 text-sm leading-6 text-emerald-800">Collection confirmed. This parcel was marked collected by reception.</div>}
    </CardContent>
  </Card>
}

function Detail({ label, value, icon: Icon }) {
  return <div className="flex min-w-0 gap-3"><span className="grid size-9 shrink-0 place-items-center rounded-xl bg-slate-50 text-slate-500"><Icon size={16}/></span><div className="min-w-0"><dt className="text-xs font-medium text-slate-400">{label}</dt><dd className="mt-1 break-words text-sm font-semibold text-slate-800">{value || '—'}</dd></div></div>
}

function pretty(value) {
  return String(value || 'unknown').replaceAll('_', ' ').toLowerCase().replace(/\b\w/g, (letter) => letter.toUpperCase())
}

function formatDateTime(value) {
  if (!value) return '—'
  return new Intl.DateTimeFormat(undefined, { dateStyle: 'medium', timeStyle: 'short' }).format(new Date(value))
}
