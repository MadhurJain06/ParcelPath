import { useRef, useState } from 'react'
import { Link } from 'react-router-dom'
import { ArrowLeft, ArrowRight, CheckCircle2, Package, ShieldCheck } from 'lucide-react'
import { getApiError } from '../../api/client.js'
import { parcelApi } from '../../api/endpoints.js'
import { useToast } from '../../components/toast-provider.jsx'
import { Button } from '../../components/ui/button.jsx'
import { Card, CardContent, CardHeader } from '../../components/ui/card.jsx'
import { Input } from '../../components/ui/input.jsx'

const UUID_PATTERN = '^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$'

export function ParcelRegisterPage() {
  const toast = useToast()
  const [form, setForm] = useState({ studentId: '', carrier: '', carrierReference: '', description: '' })
  const [submitting, setSubmitting] = useState(false)
  const [error, setError] = useState('')
  const [created, setCreated] = useState(null)
  const attempt = useRef(null)

  function update(field, value) {
    setForm((current) => ({ ...current, [field]: value }))
    setCreated(null)
  }

  async function submit(event) {
    event.preventDefault()
    setError('')
    const request = {
      studentId: form.studentId.trim(),
      carrier: form.carrier.trim() || null,
      carrierReference: form.carrierReference.trim() || null,
      description: form.description.trim() || null,
    }
    const fingerprint = JSON.stringify(request)
    if (!attempt.current || attempt.current.fingerprint !== fingerprint) {
      attempt.current = { fingerprint, key: crypto.randomUUID() }
    }
    setSubmitting(true)
    try {
      const parcel = await parcelApi.register(request, attempt.current.key)
      attempt.current = null
      setCreated(parcel)
      toast(`Parcel ${parcel.trackingCode} was registered.`)
      setForm({ studentId: '', carrier: '', carrierReference: '', description: '' })
    } catch (requestError) {
      setError(getApiError(requestError))
    } finally {
      setSubmitting(false)
    }
  }

  return <div className="animate-in">
    <Link to="/receptionist/parcels" className="inline-flex items-center gap-2 text-sm font-semibold text-slate-500 hover:text-indigo-700"><ArrowLeft size={16} /> Back to all parcels</Link>
    <div className="mt-5 flex flex-col justify-between gap-5 sm:flex-row sm:items-end"><div><div className="mb-3 inline-flex items-center gap-2 rounded-full border border-slate-200 bg-white px-3 py-1 text-[11px] font-semibold text-slate-500"><span className="size-1.5 rounded-full bg-indigo-500" /> Parcel intake</div><h1 className="text-[30px] font-semibold leading-tight tracking-[-0.035em] text-slate-950 sm:text-[36px]">Register a parcel</h1><p className="mt-2 max-w-2xl text-sm leading-6 text-slate-500">Record an arrival for a student. New parcels start in the Received state.</p></div></div>

    {created && <div className="mt-7 flex flex-col gap-4 rounded-2xl border border-emerald-200 bg-emerald-50 p-4 sm:flex-row sm:items-center sm:justify-between sm:p-5"><div className="flex items-start gap-3"><span className="grid size-9 shrink-0 place-items-center rounded-xl bg-white text-emerald-600"><CheckCircle2 size={19} /></span><div><p className="text-sm font-semibold text-emerald-900">Parcel registered successfully</p><p className="mt-1 text-sm text-emerald-800">{created.trackingCode} · {created.id}</p></div></div><Button asChild variant="secondary" size="sm"><Link to={`/receptionist/parcels/${created.id}`}>Open parcel <ArrowRight size={15} /></Link></Button></div>}

    <div className="mt-7 grid gap-6 xl:grid-cols-[minmax(0,1fr)_320px]">
      <Card>
        <CardHeader><div className="flex items-center gap-3"><span className="grid size-10 place-items-center rounded-xl bg-indigo-50 text-indigo-600"><Package size={19} /></span><div><h2 className="text-base font-semibold text-slate-900">Parcel details</h2><p className="mt-1 text-xs text-slate-400">Fields marked required must be completed.</p></div></div></CardHeader>
        <CardContent className="pt-6">
          <form onSubmit={submit} className="space-y-5">
            <div><label htmlFor="studentId" className="mb-2 block text-sm font-semibold text-slate-700">Student UUID <span className="text-rose-500">*</span></label><Input id="studentId" value={form.studentId} onChange={(event) => update('studentId', event.target.value)} placeholder="xxxxxxxx-xxxx-xxxx-xxxx-xxxxxxxxxxxx" pattern={UUID_PATTERN} maxLength={36} required aria-describedby="student-id-help" autoComplete="off" /><p id="student-id-help" className="mt-2 text-xs leading-5 text-slate-400">Parcel Service stores this UUID as a reference; it does not validate it against User Service.</p></div>
            <div className="grid gap-5 sm:grid-cols-2">
              <div><label htmlFor="carrier" className="mb-2 block text-sm font-semibold text-slate-700">Carrier <span className="font-normal text-slate-400">· optional</span></label><Input id="carrier" value={form.carrier} onChange={(event) => update('carrier', event.target.value)} placeholder="e.g. Campus Post" maxLength={200} /></div>
              <div><label htmlFor="carrierReference" className="mb-2 block text-sm font-semibold text-slate-700">Carrier reference <span className="font-normal text-slate-400">· optional</span></label><Input id="carrierReference" value={form.carrierReference} onChange={(event) => update('carrierReference', event.target.value)} placeholder="Carrier tracking number" maxLength={200} /></div>
            </div>
            <div><label htmlFor="description" className="mb-2 block text-sm font-semibold text-slate-700">Description <span className="font-normal text-slate-400">· optional</span></label><textarea id="description" value={form.description} onChange={(event) => update('description', event.target.value)} placeholder="Brief description to help identify the parcel" maxLength={1000} rows={4} className="w-full resize-y rounded-xl border border-slate-200 bg-white px-3.5 py-3 text-sm text-slate-900 shadow-sm outline-none transition placeholder:text-slate-400 focus:border-indigo-500 focus:ring-4 focus:ring-indigo-500/10" /><div className="mt-1.5 text-right text-[11px] text-slate-400">{form.description.length}/1000</div></div>
            {error && <div role="alert" className="rounded-xl border border-rose-200 bg-rose-50 px-4 py-3 text-sm leading-5 text-rose-700">{error}</div>}
            <div className="flex flex-col-reverse gap-3 border-t border-slate-100 pt-5 sm:flex-row sm:justify-end"><Button asChild variant="secondary"><Link to="/receptionist/parcels">Cancel</Link></Button><Button type="submit" disabled={submitting || !form.studentId.trim()}>{submitting ? 'Registering…' : 'Register parcel'} <ArrowRight size={16} /></Button></div>
          </form>
        </CardContent>
      </Card>
      <div className="space-y-4">
        <Card><CardContent className="pt-5 sm:pt-6"><span className="grid size-10 place-items-center rounded-xl bg-emerald-50 text-emerald-600"><ShieldCheck size={19} /></span><h3 className="mt-4 text-sm font-semibold text-slate-900">Safe, single submission</h3><p className="mt-2 text-sm leading-6 text-slate-500">A unique idempotency key protects this registration if the request must be retried. Your form values are not stored in browser storage.</p></CardContent></Card>
        <div className="rounded-2xl bg-slate-100/80 p-4"><p className="text-xs font-semibold text-slate-700">What happens next?</p><p className="mt-1.5 text-xs leading-5 text-slate-500">The parcel is recorded as Received. Mark it ready when it is placed in the pickup area; the backend then queues the student notification.</p></div>
      </div>
    </div>
  </div>
}
