import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { Activity, ArrowRight, Boxes, Package, RefreshCw, Truck, Users } from 'lucide-react'
import { getApiError } from '../../api/client.js'
import { parcelApi } from '../../api/endpoints.js'
import { Button } from '../../components/ui/button.jsx'
import { Card, CardContent, CardHeader } from '../../components/ui/card.jsx'
import { formatDate } from '../../lib/utils.js'

const statuses = ['RECEIVED', 'AWAITING_PICKUP', 'COLLECTED']

export function AdminOverviewPage() {
  const [metrics, setMetrics] = useState(null)
  const [activity, setActivity] = useState(null)
  const [loading, setLoading] = useState(true)
  const [reload, setReload] = useState(0)

  useEffect(() => {
    let active = true
    setLoading(true)
    Promise.allSettled([
      parcelApi.list({ page: 0, size: 1 }),
      ...statuses.map((status) => parcelApi.list({ page: 0, size: 1, status })),
      parcelApi.list({ page: 0, size: 5 }),
    ]).then(async (results) => {
      if (!active) return
      const counts = results.slice(0, 4).map((result) => result.status === 'fulfilled' ? result.value.totalItems : null)
      const latestResult = results[4]
      const latest = latestResult.status === 'fulfilled' ? latestResult.value.items : []
      const histories = latest.length
        ? await Promise.allSettled(latest.map((parcel) => parcelApi.history(parcel.id, 0, 100)))
        : []
      if (!active) return
      const events = histories.flatMap((result, index) => result.status === 'fulfilled'
        ? result.value.items.map((event) => ({ ...event, trackingCode: latest[index].trackingCode }))
        : [])
      events.sort((a, b) => new Date(b.changedAt) - new Date(a.changedAt))
      setMetrics({ total: counts[0], RECEIVED: counts[1], AWAITING_PICKUP: counts[2], COLLECTED: counts[3] })
      setActivity({ events: events.slice(0, 8), parcelCount: latest.length, failed: latestResult.status === 'rejected' || histories.some((result) => result.status === 'rejected') })
      setLoading(false)
    })
    return () => { active = false }
  }, [reload])

  const cards = [
    { label: 'Total parcels', value: metrics?.total, icon: Package, tone: 'indigo' },
    { label: 'Received', value: metrics?.RECEIVED, icon: Boxes, tone: 'sky' },
    { label: 'Awaiting pickup', value: metrics?.AWAITING_PICKUP, icon: Truck, tone: 'amber' },
    { label: 'Collected', value: metrics?.COLLECTED, icon: Activity, tone: 'emerald' },
  ]

  return <div className="animate-in">
    <div className="flex flex-col justify-between gap-5 sm:flex-row sm:items-end"><div><div className="mb-3 inline-flex items-center gap-2 rounded-full border border-slate-200 bg-white px-3 py-1 text-[11px] font-semibold text-slate-500"><span className="size-1.5 rounded-full bg-indigo-500"/> Administration</div><h1 className="text-[30px] font-semibold leading-tight tracking-[-0.035em] text-slate-950 sm:text-[36px]">Campus overview</h1><p className="mt-2 max-w-2xl text-sm leading-6 text-slate-500">Live parcel totals and recent status changes from Parcel Service.</p></div><Button variant="secondary" size="sm" disabled={loading} onClick={() => setReload((value) => value + 1)}><RefreshCw size={14} className={loading ? 'animate-spin' : ''}/> Refresh data</Button></div>

    <section className="mt-8 grid gap-4 sm:grid-cols-2 xl:grid-cols-4" aria-label="Parcel metrics">{cards.map(({ label, value, icon: Icon, tone }) => <Metric key={label} label={label} value={value} icon={Icon} tone={tone} loading={loading}/>)}</section>

    <section className="mt-8 grid items-start gap-6 xl:grid-cols-[minmax(0,1fr)_340px]">
      <Card><CardHeader><div className="flex items-center justify-between"><div><h2 className="text-base font-semibold text-slate-900">Recent parcel activity</h2><p className="mt-1 text-sm text-slate-400">Status history from the five newest parcels.</p></div><Activity size={18} className="text-slate-400"/></div></CardHeader><CardContent className="pt-5">
        {loading ? <div className="space-y-4">{[1,2,3].map((item) => <div key={item} className="h-12 animate-pulse rounded-lg bg-slate-50"/>)}</div>
          : activity?.events.length ? <ol className="space-y-4">{activity.events.map((event) => <li key={event.id} className="flex flex-col gap-1 border-b border-slate-100 pb-4 last:border-0 sm:flex-row sm:items-center sm:justify-between"><div className="min-w-0"><p className="text-sm font-semibold text-slate-800">{event.trackingCode}</p><p className="mt-1 text-xs text-slate-500">{event.fromStatus ? `${pretty(event.fromStatus)} → ` : ''}{pretty(event.toStatus)}</p></div><time className="shrink-0 text-xs text-slate-400">{formatDate(event.changedAt)}</time></li>)}</ol>
          : <p className="py-7 text-center text-sm text-slate-500">No recent status changes were returned.</p>}
        {!loading && <p className="mt-4 text-xs leading-5 text-slate-400">{activity?.failed ? 'Some history requests failed. ' : ''}Parcel Service has no global activity feed, so this view checks up to five newest parcels only.</p>}
      </CardContent></Card>

      <Card><CardHeader><div className="flex size-10 items-center justify-center rounded-xl bg-indigo-50 text-indigo-600"><Users size={19}/></div><h2 className="mt-4 text-base font-semibold text-slate-900">User administration</h2><p className="mt-1 text-sm leading-6 text-slate-500">Provision accounts or inspect an account by its UUID.</p></CardHeader><CardContent className="pt-5"><div className="rounded-xl border border-amber-100 bg-amber-50 px-4 py-3 text-xs leading-5 text-amber-800">A user-list API is not available. The dashboard does not show a directory or fabricated user records.</div><div className="mt-4 flex flex-col gap-2"><Button asChild><Link to="/admin/users/new">Create user <ArrowRight size={15}/></Link></Button><Button asChild variant="secondary"><Link to="/admin/users">Look up a user</Link></Button></div><Button asChild variant="ghost" className="mt-3 w-full"><Link to="/admin/parcels">Open parcel monitoring <ArrowRight size={15}/></Link></Button></CardContent></Card>
    </section>
  </div>
}

function Metric({ label, value, icon: Icon, tone, loading }) {
  const colors = { indigo: 'bg-indigo-50 text-indigo-600', sky: 'bg-sky-50 text-sky-600', amber: 'bg-amber-50 text-amber-600', emerald: 'bg-emerald-50 text-emerald-600' }
  return <Card><CardContent className="flex items-start justify-between pt-5"><div><p className="text-sm font-medium text-slate-500">{label}</p><p className="mt-3 text-3xl font-semibold tracking-tight text-slate-950">{loading ? <span className="inline-block h-9 w-12 animate-pulse rounded-lg bg-slate-100"/> : value == null ? <span className="text-base text-slate-400">Unavailable</span> : value}</p><p className="mt-1 text-xs text-slate-400">{value == null && !loading ? 'Parcel API did not return this metric' : 'Live Parcel Service count'}</p></div><span className={`grid size-10 place-items-center rounded-xl ${colors[tone]}`}><Icon size={19}/></span></CardContent></Card>
}

function pretty(value) { return String(value || '').replaceAll('_', ' ').toLowerCase().replace(/\b\w/g, (letter) => letter.toUpperCase()) }
