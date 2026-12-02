import { cn } from '../../lib/utils.js'

const statusStyles = {
  RECEIVED: 'bg-sky-50 text-sky-700 ring-sky-600/10',
  AWAITING_PICKUP: 'bg-amber-50 text-amber-700 ring-amber-600/10',
  COLLECTED: 'bg-emerald-50 text-emerald-700 ring-emerald-600/10',
}

export function StatusBadge({ status }) {
  return <span className={cn('inline-flex items-center rounded-full px-2.5 py-1 text-[11px] font-semibold ring-1 ring-inset', statusStyles[status] || 'bg-slate-100 text-slate-600 ring-slate-500/10')}>
    {String(status || 'UNKNOWN').replaceAll('_', ' ').toLowerCase().replace(/\b\w/g, (letter) => letter.toUpperCase())}
  </span>
}
