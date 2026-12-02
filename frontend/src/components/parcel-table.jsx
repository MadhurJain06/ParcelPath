import { Link } from 'react-router-dom'
import { ArrowUpRight, Package } from 'lucide-react'
import { formatDate } from '../lib/utils.js'
import { StatusBadge } from './ui/badge.jsx'

export function ParcelTable({ parcels, loading, emptyTitle = 'No parcels found', emptyText = 'Try adjusting the filters or check again later.' }) {
  if (loading) return <div className="space-y-3 p-5 sm:p-6" aria-label="Loading parcels">
    {[0, 1, 2, 3].map((item) => <div key={item} className="h-14 animate-pulse rounded-xl bg-slate-50" />)}
  </div>

  if (!parcels?.length) return <div className="px-5 py-14 text-center sm:px-6"><span className="mx-auto grid size-12 place-items-center rounded-2xl bg-slate-50 text-slate-400"><Package size={21} /></span><p className="mt-4 text-sm font-semibold text-slate-800">{emptyTitle}</p><p className="mt-1.5 text-sm text-slate-400">{emptyText}</p></div>

  return <>
    <div className="grid grid-cols-[minmax(0,1fr)_auto] gap-3 border-b border-slate-100 px-5 py-3 text-[10px] font-bold uppercase tracking-[0.13em] text-slate-400 sm:grid-cols-[1.3fr_1fr_1fr_auto] sm:px-6">
      <span>Parcel</span><span className="hidden sm:block">Received</span><span className="hidden sm:block">Status</span><span className="text-right">Open</span>
    </div>
    <div className="divide-y divide-slate-100">
      {parcels.map((parcel) => <div key={parcel.id} className="grid grid-cols-[minmax(0,1fr)_auto] items-center gap-3 px-5 py-4 sm:grid-cols-[1.3fr_1fr_1fr_auto] sm:px-6">
        <div className="min-w-0"><Link to={`/receptionist/parcels/${parcel.id}`} className="truncate text-sm font-semibold text-slate-800 hover:text-indigo-700 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-indigo-500">{parcel.trackingCode}</Link><p className="mt-1 truncate text-[11px] text-slate-400">{parcel.id}</p><p className="mt-1 text-xs text-slate-400 sm:hidden">{formatDate(parcel.receivedAt)}</p></div>
        <span className="hidden text-sm text-slate-500 sm:block">{formatDate(parcel.receivedAt)}</span>
        <span className="hidden sm:block"><StatusBadge status={parcel.status} /></span>
        <div className="flex items-center gap-2 justify-self-end"><span className="sm:hidden"><StatusBadge status={parcel.status} /></span><Link to={`/receptionist/parcels/${parcel.id}`} aria-label={`Open parcel ${parcel.trackingCode}`} className="grid size-9 place-items-center rounded-lg text-slate-400 hover:bg-slate-100 hover:text-indigo-700 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-indigo-500"><ArrowUpRight size={17} /></Link></div>
      </div>)}
    </div>
  </>
}
