import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { ArrowUpRight, Bell, Boxes, CheckCircle2, Clock3, Package, RefreshCw, ShieldCheck, Users } from 'lucide-react'
import { getApiError } from '../../api/client.js'
import { notificationApi, parcelApi } from '../../api/endpoints.js'
import { Button } from '../../components/ui/button.jsx'
import { Card, CardContent, CardHeader } from '../../components/ui/card.jsx'
import { StatusBadge } from '../../components/ui/badge.jsx'
import { formatDate } from '../../lib/utils.js'
import { useAuthStore } from '../../store/auth-store.js'

const copy = {
  ADMIN: { greeting: 'Your campus, at a glance', description: 'A central workspace for the people and parcels moving across campus.' },
  RECEPTIONIST: { greeting: 'The front desk, in focus', description: 'Keep an eye on the parcels that have arrived and are moving through reception.' },
  STUDENT: { greeting: 'Your parcels, together', description: 'See what has arrived and keep your collection details close at hand.' },
}

export function DashboardPage({ role }) {
  const user = useAuthStore((state) => state.user)
  const [snapshot, setSnapshot] = useState({ parcels: null, notifications: null })
  const [loading, setLoading] = useState(role !== 'ADMIN')
  const [error, setError] = useState('')
  const [reload, setReload] = useState(0)

  useEffect(() => {
    if (role === 'ADMIN') return undefined
    let current = true
    setLoading(true)
    setError('')
    const requests = role === 'STUDENT'
      ? [parcelApi.mine(), notificationApi.unread()]
      : [parcelApi.list()]
    Promise.allSettled(requests).then((results) => {
      if (!current) return
      const parcelResult = results[0]
      const notificationResult = role === 'STUDENT' ? results[1] : null
      setSnapshot({
        parcels: parcelResult.status === 'fulfilled' ? parcelResult.value : null,
        notifications: notificationResult?.status === 'fulfilled' ? notificationResult.value : null,
      })
      const failure = results.find((result) => result.status === 'rejected')
      if (failure) setError(getApiError(failure.reason))
      setLoading(false)
    })
    return () => { current = false }
  }, [role, reload])

  const parcels = snapshot.parcels?.items || []
  const total = snapshot.parcels?.totalItems ?? 0
  const unread = snapshot.notifications?.totalItems ?? 0

  return (
    <div className="animate-in">
      <div className="flex flex-col justify-between gap-5 sm:flex-row sm:items-end">
        <div><div className="mb-3 inline-flex items-center gap-2 rounded-full border border-slate-200 bg-white px-3 py-1 text-[11px] font-semibold text-slate-500"><span className="size-1.5 rounded-full bg-emerald-500" /> Campus workspace</div><h1 className="text-[30px] font-semibold leading-tight tracking-[-0.035em] text-slate-950 sm:text-[36px]">{copy[role].greeting}</h1><p className="mt-2 max-w-2xl text-sm leading-6 text-slate-500">{copy[role].description}</p></div>
        {role !== 'ADMIN' && <Button variant="secondary" size="sm" onClick={() => setReload((value) => value + 1)} disabled={loading}><RefreshCw size={14} className={loading ? 'animate-spin' : ''} /> Refresh data</Button>}
      </div>

      {role === 'STUDENT' && <div className="mt-8 grid gap-4 sm:grid-cols-2 xl:max-w-3xl">
        <MetricCard icon={Package} label="Parcels on record" value={snapshot.parcels ? total : '—'} detail="Across your campus account" color="indigo" loading={loading} />
        <MetricCard icon={Bell} label="Unread notices" value={snapshot.notifications ? unread : '—'} detail="Parcel-ready updates" color="amber" loading={loading} />
      </div>}
      {role === 'RECEPTIONIST' && <div className="mt-8 grid gap-4 sm:grid-cols-2 xl:max-w-3xl">
        <MetricCard icon={Boxes} label="Parcels on record" value={snapshot.parcels ? total : '—'} detail="Visible in the reception queue" color="indigo" loading={loading} />
        <MetricCard icon={Clock3} label="Workspace access" value="Active" detail="Signed in as reception staff" color="emerald" />
      </div>}

      {error && <div role="alert" className="mt-6 flex flex-col gap-3 rounded-xl border border-rose-200 bg-rose-50 px-4 py-3 text-sm text-rose-700 sm:flex-row sm:items-center sm:justify-between"><span>{error}</span><Button variant="secondary" size="sm" onClick={() => setReload((value) => value + 1)}>Try again</Button></div>}

      {role === 'STUDENT' && <section className="mt-8">
        <div className="mb-4 flex items-end justify-between"><div><p className="text-xs font-bold uppercase tracking-[0.15em] text-indigo-600">Your activity</p><h2 className="mt-1 text-lg font-semibold tracking-tight text-slate-900">Recent parcels</h2></div><span className="text-xs font-medium text-slate-400">Showing latest 5</span></div>
        <Card><ParcelTable parcels={parcels} loading={loading} clickable emptyTitle="Nothing to track yet" emptyText="When a parcel is registered for you, it will appear here." /></Card>
      </section>}

      {role === 'RECEPTIONIST' && <section className="mt-8">
        <div className="mb-4 flex items-end justify-between"><div><p className="text-xs font-bold uppercase tracking-[0.15em] text-indigo-600">At reception</p><h2 className="mt-1 text-lg font-semibold tracking-tight text-slate-900">Recent parcel activity</h2></div><span className="text-xs font-medium text-slate-400">Showing latest 5</span></div>
        <Card><ParcelTable parcels={parcels} loading={loading} emptyTitle="The parcel queue is clear" emptyText="Newly registered parcels will show up here." /></Card>
      </section>}

      {role === 'ADMIN' && <section className="mt-8 grid gap-4 md:grid-cols-2 xl:grid-cols-3">
        <FeatureCard icon={Users} title="People & access" description="Account provisioning, role assignment, and activation controls belong in this workspace." />
        <FeatureCard icon={Package} title="Campus operations" description="Parcel service visibility will be added as the admin workflows are brought online." />
        <FeatureCard icon={ShieldCheck} title="Access protected" description="This area is available only to accounts authenticated with the Admin role." />
      </section>}

      <div className="mt-8 flex flex-wrap items-center justify-between gap-3 border-t border-slate-200 pt-5 text-xs text-slate-400"><span>Signed in as <span className="font-semibold text-slate-600">{user?.displayName}</span></span><span className="inline-flex items-center gap-1.5"><CheckCircle2 size={13} className="text-emerald-500" /> Session protected <ArrowUpRight size={13} /></span></div>
    </div>
  )
}

function MetricCard({ icon: Icon, label, value, detail, color, loading }) {
  const colors = { indigo: 'bg-indigo-50 text-indigo-600', amber: 'bg-amber-50 text-amber-600', emerald: 'bg-emerald-50 text-emerald-600' }
  return <Card><CardContent className="flex items-start justify-between pt-5 sm:pt-6"><div><p className="text-sm font-medium text-slate-500">{label}</p><p className="mt-3 text-3xl font-semibold tracking-tight text-slate-950">{loading ? <span className="inline-block h-9 w-14 animate-pulse rounded-lg bg-slate-100" /> : value}</p><p className="mt-1.5 text-xs text-slate-400">{detail}</p></div><span className={`grid size-11 place-items-center rounded-xl ${colors[color]}`}><Icon size={20} /></span></CardContent></Card>
}

function ParcelTable({ parcels, loading, clickable = false, emptyTitle, emptyText }) {
  return <>
    <div className="grid grid-cols-[1fr_auto] border-b border-slate-100 px-5 py-3 text-[10px] font-bold uppercase tracking-[0.13em] text-slate-400 sm:grid-cols-[1.3fr_1fr_1fr_auto] sm:px-6"><span>Parcel</span><span className="hidden sm:block">Received</span><span className="hidden sm:block">Status</span><span className="text-right">State</span></div>
    {loading ? <div className="space-y-3 p-5 sm:p-6">{[0, 1, 2].map((item) => <div key={item} className="h-12 animate-pulse rounded-xl bg-slate-50" />)}</div>
      : parcels.length ? <div className="divide-y divide-slate-100">{parcels.map((parcel) => {
        const row = <><div className="min-w-0"><p className="truncate text-sm font-semibold text-slate-800">{parcel.trackingCode}</p><p className="mt-1 text-xs text-slate-400 sm:hidden">{formatDate(parcel.receivedAt)}</p></div><span className="hidden text-sm text-slate-500 sm:block">{formatDate(parcel.receivedAt)}</span><span className="hidden sm:block"><StatusBadge status={parcel.status} /></span><span className="justify-self-end"><span className="sm:hidden"><StatusBadge status={parcel.status} /></span><span className="hidden text-slate-300 sm:block"><ArrowUpRight size={16} /></span></span></>
        return clickable
          ? <Link key={parcel.id} to={`/student/parcels/${parcel.id}`} aria-label={`View parcel ${parcel.trackingCode}`} className="grid grid-cols-[1fr_auto] items-center gap-2 px-5 py-4 transition hover:bg-indigo-50/50 focus-visible:z-10 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-inset focus-visible:ring-indigo-500 sm:grid-cols-[1.3fr_1fr_1fr_auto] sm:px-6">{row}</Link>
          : <div key={parcel.id} className="grid grid-cols-[1fr_auto] items-center gap-2 px-5 py-4 sm:grid-cols-[1.3fr_1fr_1fr_auto] sm:px-6">{row}</div>
      })}</div>
      : <div className="px-5 py-12 text-center sm:px-6"><span className="mx-auto grid size-12 place-items-center rounded-2xl bg-slate-50 text-slate-400"><Package size={21} /></span><p className="mt-4 text-sm font-semibold text-slate-800">{emptyTitle}</p><p className="mt-1.5 text-sm text-slate-400">{emptyText}</p></div>}
  </>
}

function FeatureCard({ icon: Icon, title, description }) {
  return <Card><CardHeader><span className="grid size-10 place-items-center rounded-xl bg-indigo-50 text-indigo-600"><Icon size={19} /></span><h2 className="mt-5 text-base font-semibold text-slate-900">{title}</h2></CardHeader><CardContent><p className="mt-2 text-sm leading-6 text-slate-500">{description}</p><span className="mt-5 inline-flex items-center gap-1.5 text-xs font-semibold text-slate-400">Workspace foundation <ArrowUpRight size={13} /></span></CardContent></Card>
}
