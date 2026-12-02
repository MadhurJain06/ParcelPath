import { useCallback, useEffect, useRef, useState } from 'react'
import { useSearchParams } from 'react-router-dom'
import { Check, ClipboardCheck, KeyRound, RefreshCw, ShieldCheck } from 'lucide-react'
import { getApiError } from '../../api/client.js'
import { parcelApi } from '../../api/endpoints.js'
import { ParcelPagination } from '../../components/parcel-pagination.jsx'
import { useToast } from '../../components/toast-provider.jsx'
import { Button } from '../../components/ui/button.jsx'
import { Card } from '../../components/ui/card.jsx'
import { Input } from '../../components/ui/input.jsx'
import { Modal } from '../../components/ui/modal.jsx'
import { formatDate } from '../../lib/utils.js'

export function PickupVerificationPage() {
  const toast = useToast()
  const [searchParams, setSearchParams] = useSearchParams()
  const requestedParcelId = searchParams.get('parcelId')
  const [page, setPage] = useState(0)
  const [size, setSize] = useState(10)
  const [queue, setQueue] = useState(null)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const [reload, setReload] = useState(0)
  const [selected, setSelected] = useState(null)
  const [otp, setOtp] = useState('')
  const [submitting, setSubmitting] = useState(false)
  const [verifyError, setVerifyError] = useState('')
  const attempt = useRef(null)

  const loadQueue = useCallback(async () => {
    setLoading(true)
    setError('')
    try {
      setQueue(await parcelApi.list({ page, size, status: 'AWAITING_PICKUP' }))
    } catch (requestError) {
      setError(getApiError(requestError))
    } finally {
      setLoading(false)
    }
  }, [page, size])

  useEffect(() => { loadQueue() }, [loadQueue, reload])

  useEffect(() => {
    if (!requestedParcelId) return
    let active = true
    parcelApi.details(requestedParcelId).then((details) => {
      if (!active) return
      if (details.status === 'AWAITING_PICKUP') openVerification(details)
      else setVerifyError('This parcel is no longer awaiting pickup.')
      setSearchParams({}, { replace: true })
    }).catch((requestError) => {
      if (active) setVerifyError(getApiError(requestError))
    })
    return () => { active = false }
  // Open once for a detail-page handoff; selected parcel stays in memory.
  // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [requestedParcelId])

  function openVerification(parcel) {
    attempt.current = null
    setSelected(parcel)
    setOtp('')
    setVerifyError('')
  }

  const closeVerification = useCallback(() => {
    if (submitting) return
    setSelected(null)
    setOtp('')
    setVerifyError('')
    attempt.current = null
  }, [submitting])

  async function verify(event) {
    event.preventDefault()
    if (!selected || !/^[0-9]{6}$/.test(otp)) return
    const fingerprint = `${selected.id}:${otp}`
    if (!attempt.current || attempt.current.fingerprint !== fingerprint) {
      attempt.current = { fingerprint, key: crypto.randomUUID() }
    }
    setSubmitting(true)
    setVerifyError('')
    try {
      const result = await parcelApi.verifyPickup(selected.id, otp, attempt.current.key)
      attempt.current = null
      setSelected(null)
      setOtp('')
      setSearchParams({}, { replace: true })
      toast(`${selected.trackingCode} was collected successfully.`)
      setPage(0)
      setReload((value) => value + 1)
      if (result.status !== 'COLLECTED') toast('The API returned an unexpected collection status.', 'error')
    } catch (requestError) {
      setVerifyError(getApiError(requestError))
      if (requestError.response?.status === 409) setReload((value) => value + 1)
    } finally {
      setSubmitting(false)
    }
  }

  return <div className="animate-in">
    <div className="flex flex-col justify-between gap-5 sm:flex-row sm:items-end"><div><div className="mb-3 inline-flex items-center gap-2 rounded-full border border-slate-200 bg-white px-3 py-1 text-[11px] font-semibold text-slate-500"><span className="size-1.5 rounded-full bg-amber-500" /> Counter operations</div><h1 className="text-[30px] font-semibold leading-tight tracking-[-0.035em] text-slate-950 sm:text-[36px]">Collection verification</h1><p className="mt-2 max-w-2xl text-sm leading-6 text-slate-500">Select a parcel awaiting pickup and verify the six-digit code provided by its student.</p></div><Button variant="secondary" size="sm" onClick={() => setReload((value) => value + 1)} disabled={loading}><RefreshCw size={14} className={loading ? 'animate-spin' : ''} /> Refresh queue</Button></div>

    <div className="mt-6 flex flex-wrap items-center gap-2 rounded-xl border border-indigo-100 bg-indigo-50/70 px-4 py-3 text-xs leading-5 text-indigo-800"><ShieldCheck size={16} className="shrink-0" /> OTPs are sent only to Parcel Service for verification and are kept in memory only while this dialog is open.</div>
    {verifyError && !selected && <div role="alert" className="mt-4 rounded-xl border border-rose-200 bg-rose-50 px-4 py-3 text-sm text-rose-700">{verifyError}</div>}
    {error && <div role="alert" className="mt-4 flex flex-col gap-3 rounded-xl border border-rose-200 bg-rose-50 px-4 py-3 text-sm text-rose-700 sm:flex-row sm:items-center sm:justify-between"><span>{error}</span><Button size="sm" variant="secondary" onClick={() => setReload((value) => value + 1)}>Retry</Button></div>}

    <Card className="mt-6 overflow-hidden">
      <div className="flex flex-col justify-between gap-2 border-b border-slate-100 px-5 py-4 sm:flex-row sm:items-center sm:px-6"><div className="flex items-center gap-3"><span className="grid size-9 place-items-center rounded-xl bg-amber-50 text-amber-600"><ClipboardCheck size={18} /></span><div><h2 className="text-sm font-semibold text-slate-900">Awaiting pickup</h2><p className="mt-0.5 text-xs text-slate-400">Only parcels in this state can be collected.</p></div></div><span className="text-xs font-medium text-slate-400">{queue?.totalItems ?? '—'} parcels</span></div>
      <div className="grid grid-cols-[minmax(0,1fr)_auto] gap-3 border-b border-slate-100 px-5 py-3 text-[10px] font-bold uppercase tracking-[0.13em] text-slate-400 sm:grid-cols-[1fr_1fr_auto] sm:px-6"><span>Parcel</span><span className="hidden sm:block">Received</span><span className="text-right">Action</span></div>
      {loading ? <div className="space-y-3 p-5 sm:p-6">{[0, 1, 2].map((item) => <div key={item} className="h-14 animate-pulse rounded-xl bg-slate-50" />)}</div>
        : queue?.items.length ? <div className="divide-y divide-slate-100">{queue.items.map((parcel) => <div key={parcel.id} className="grid grid-cols-[minmax(0,1fr)_auto] items-center gap-3 px-5 py-4 sm:grid-cols-[1fr_1fr_auto] sm:px-6"><div className="min-w-0"><p className="truncate text-sm font-semibold text-slate-800">{parcel.trackingCode}</p><p className="mt-1 truncate text-[11px] text-slate-400">{parcel.id}</p><p className="mt-1 text-xs text-slate-400 sm:hidden">Received {formatDate(parcel.receivedAt)}</p></div><span className="hidden text-sm text-slate-500 sm:block">{formatDate(parcel.receivedAt)}</span><Button size="sm" variant="secondary" className="justify-self-end" onClick={() => openVerification(parcel)}><KeyRound size={14} /> Verify OTP</Button></div>)}</div>
          : <div className="px-5 py-14 text-center sm:px-6"><span className="mx-auto grid size-12 place-items-center rounded-2xl bg-slate-50 text-slate-400"><Check size={21} /></span><p className="mt-4 text-sm font-semibold text-slate-800">{error ? 'Pickup queue unavailable' : 'No parcels awaiting pickup'}</p><p className="mt-1.5 text-sm text-slate-400">{error ? 'Parcel records could not be loaded.' : 'Parcels appear here after they are marked ready.'}</p></div>}
      {queue && <ParcelPagination page={queue.page} size={queue.size} totalItems={queue.totalItems} onPageChange={setPage} onSizeChange={(value) => { setSize(value); setPage(0) }} />}
    </Card>

    {selected && <Modal title="Verify pickup code" description={`Confirm collection of ${selected.trackingCode}. Only submit the code given to you by the student.`} onClose={closeVerification} footer={<><Button type="button" variant="secondary" onClick={closeVerification} disabled={submitting}>Cancel</Button><Button type="submit" form="pickup-verification-form" disabled={submitting || otp.length !== 6}>{submitting ? 'Verifying…' : 'Verify and collect'} <Check size={16} /></Button></>}>
      <form id="pickup-verification-form" onSubmit={verify} className="space-y-4"><div><label htmlFor="pickup-otp" className="mb-2 block text-sm font-semibold text-slate-700">Six-digit student OTP</label><Input id="pickup-otp" type="text" inputMode="numeric" pattern="[0-9]{6}" maxLength={6} autoComplete="off" value={otp} onChange={(event) => { setOtp(event.target.value.replace(/\D/g, '').slice(0, 6)); setVerifyError('') }} placeholder="000000" className="h-14 text-center font-mono text-2xl tracking-[0.5em]" required aria-describedby="otp-help" autoFocus /><p id="otp-help" className="mt-2 text-xs leading-5 text-slate-400">The code is verified by Pickup Service and is never stored in browser storage.</p></div>{verifyError && <div role="alert" className="rounded-xl border border-rose-200 bg-rose-50 px-3.5 py-3 text-sm leading-5 text-rose-700">{verifyError}</div>}</form>
    </Modal>}
  </div>
}
