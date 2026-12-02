import { useEffect, useState } from 'react'
import { Activity, Boxes, Package, RefreshCw, Truck } from 'lucide-react'
import { getApiError } from '../../api/client.js'
import { parcelApi } from '../../api/endpoints.js'
import { ParcelTable } from '../../components/parcel-table.jsx'
import { Button } from '../../components/ui/button.jsx'
import { Card, CardContent, CardHeader } from '../../components/ui/card.jsx'
import { formatDate } from '../../lib/utils.js'

const statusCounts = [
  { key: 'RECEIVED', label: 'New arrivals', icon: Package, color: 'indigo' },
  { key: 'AWAITING_PICKUP', label: 'Awaiting pickup', icon: Boxes, color: 'amber' },
  { key: 'COLLECTED', label: 'Collected', icon: Truck, color: 'emerald' },
]

export function OverviewPage() {
  const [overview, setOverview] = useState(null)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const [reload, setReload] = useState(0)

  useEffect(() => {
    let active = true
    setLoading(true)
    setError('')
    const calls = [
      parcelApi.list({ page: 0, size: 1 }),
      ...statusCounts.map(({ key }) => parcelApi.list({ page: 0, size: 1, status: key })),
      parcelApi.list({ page: 0, size: 5 }),
    ]
    Promise.allSettled(calls).then(async (results) => {
      const recentResult = results[4]
      const recent = recentResult.status === 'fulfilled' ? recentResult.value.items : []
      const histories = recent.length
        ? await Promise.allSettled(recent.map((parcel) => parcelApi.history(parcel.id, 0, 100)))
        : []
      if (!active) return

      const failures = [...results, ...histories].filter((result) => result.status === 'rejected')
      const activity = histories.flatMap((result, index) => result.status === 'fulfilled'
        ? result.value.items.map((entry) => ({ ...entry, trackingCode: recent[index].trackingCode }))
        : []).sort((left, right) => new Date(right.changedAt) - new Date(left.changedAt)).slice(0, 6)
      setOverview({
        total: results[0].status === 'fulfilled' ? results[0].value.totalItems : null,
        counts: Object.fromEntries(statusCounts.map(({ key }, index) => [key,
          results[index + 1].status === 'fulfilled' ? results[index + 1].value.totalItems : null])),
        recentLoaded: recentResult.status === 'fulfilled',
        recent,
        activity,
      })
      if (failures.length) setError(getApiError(failures[0].reason))
      setLoading(false)
    })
    return () => { active = false }
  }, [reload])

  return <div className="animate-in">
    <div className="flex flex-col justify-between gap-5 sm:flex-row sm:items-end">
      <div><div className="mb-3 inline-flex items-center gap-2 rounded-full border border-slate-200 bg-white px-3 py-1 text-[11px] font-semibold text-slate-500"><span className="size-1.5 rounded-full bg-emerald-500" /> Reception desk</div><h1 className="text-[30px] font-semibold leading-tight tracking-[-0.035em] text-slate-950 sm:text-[36px]">The front desk, in focus</h1><p className="mt-2 max-w-2xl text-sm leading-6 text-slate-500">A live snapshot of campus parcels, from arrival through collection.</p></div>
      <Button variant="secondary" size="sm" onClick={() => setReload((value) => value + 1)} disabled={loading}><RefreshCw size={14} className={loading ? 'animate-spin' : ''} /> Refresh overview</Button>
    </div>

    {error && <div role="alert" className="mt-6 flex flex-col gap-3 rounded-xl border border-rose-200 bg-rose-50 px-4 py-3 text-sm text-rose-700 sm:flex-row sm:items-center sm:justify-between"><span>{error}</span><Button variant="secondary" size="sm" onClick={() => setReload((value) => value + 1)}>Try again</Button></div>}

    <div className="mt-8 grid gap-4 sm:grid-cols-2 xl:grid-cols-4">
      <Metric label="Total parcels" value={overview?.total} icon={Package} color="indigo" loading={loading} />
      {statusCounts.map(({ key, label, icon, color }) => <Metric key={key} label={label} value={overview?.counts[key]} icon={icon} color={color} loading={loading} />)}
    </div>

    <div className="mt-8 grid gap-6 xl:grid-cols-[1.2fr_0.8fr]">
      <section><div className="mb-4 flex items-end justify-between"><div><p className="text-xs font-bold uppercase tracking-[0.15em] text-indigo-600">Latest intake</p><h2 className="mt-1 text-lg font-semibold tracking-tight text-slate-900">Recently registered</h2></div><span className="text-xs font-medium text-slate-400">Newest 5</span></div>
        <Card><ParcelTable parcels={overview?.recent || []} loading={loading} emptyTitle={overview && !overview.recentLoaded ? 'Recent intake unavailable' : 'The parcel shelf is clear'} emptyText={overview && !overview.recentLoaded ? 'Parcel Service could not load the latest registrations.' : 'New arrivals appear after they are registered.'} /></Card>
      </section>
      <section><div className="mb-4 flex items-end justify-between"><div><p className="text-xs font-bold uppercase tracking-[0.15em] text-indigo-600">Parcel history</p><h2 className="mt-1 text-lg font-semibold tracking-tight text-slate-900">Recent status activity</h2></div><Activity size={17} className="text-slate-400" /></div>
        <Card className="min-h-[260px]">
          <CardHeader><p className="text-xs leading-5 text-slate-400">History from the five newest parcels. Parcel Service does not provide a global updated-parcels feed.</p></CardHeader>
          <CardContent className="pt-4">
            {loading ? <div className="space-y-4">{[0, 1, 2].map((item) => <div key={item} className="h-12 animate-pulse rounded-lg bg-slate-50" />)}</div>
              : overview?.activity.length ? <ol className="space-y-4">{overview.activity.map((entry) => <li key={entry.id} className="flex gap-3"><span className="relative mt-1.5 flex size-2.5 shrink-0"><span className="absolute inline-flex size-full rounded-full bg-indigo-300 opacity-50" /><span className="relative inline-flex size-2.5 rounded-full bg-indigo-500" /></span><div className="min-w-0 flex-1"><div className="flex flex-wrap items-center justify-between gap-x-3 gap-y-1"><p className="text-sm font-semibold text-slate-800">{entry.toStatus === 'RECEIVED' ? 'Parcel received' : `Moved to ${labelStatus(entry.toStatus)}`}</p><time className="text-[11px] text-slate-400">{formatDate(entry.changedAt)}</time></div><p className="mt-1 truncate text-xs text-slate-500">{entry.trackingCode}{entry.fromStatus ? ` · from ${labelStatus(entry.fromStatus)}` : ''}</p></div></li>)}</ol>
                : <p className="py-8 text-center text-sm text-slate-400">No status history available for the newest parcels.</p>}
          </CardContent>
        </Card>
      </section>
    </div>
  </div>
}

function Metric({ label, value, icon: Icon, color, loading }) {
  const colors = { indigo: 'bg-indigo-50 text-indigo-600', amber: 'bg-amber-50 text-amber-600', emerald: 'bg-emerald-50 text-emerald-600' }
  return <Card><CardContent className="flex items-start justify-between pt-5 sm:pt-6"><div><p className="text-sm font-medium text-slate-500">{label}</p><p className="mt-3 text-3xl font-semibold tracking-tight text-slate-950">{loading ? <span className="inline-block h-9 w-14 animate-pulse rounded-lg bg-slate-100" /> : value ?? '—'}</p><p className="mt-1.5 text-xs text-slate-400">Live from Parcel Service</p></div><span className={`grid size-11 place-items-center rounded-xl ${colors[color]}`}><Icon size={20} /></span></CardContent></Card>
}

function labelStatus(status) {
  return status?.replaceAll('_', ' ').toLowerCase().replace(/\b\w/g, (letter) => letter.toUpperCase()) || 'Unknown'
}
