import { ChevronLeft, ChevronRight } from 'lucide-react'
import { Button } from './ui/button.jsx'

export function ParcelPagination({ page, size, totalItems, onPageChange, onSizeChange }) {
  const pages = Math.max(1, Math.ceil(totalItems / size))
  const start = totalItems === 0 ? 0 : page * size + 1
  const end = Math.min(totalItems, (page + 1) * size)
  return <div className="flex flex-col gap-3 border-t border-slate-100 px-5 py-4 sm:flex-row sm:items-center sm:justify-between sm:px-6">
    <p className="text-xs text-slate-500">Showing <span className="font-semibold text-slate-700">{start}–{end}</span> of <span className="font-semibold text-slate-700">{totalItems}</span></p>
    <div className="flex items-center justify-between gap-3 sm:justify-end">
      <label className="flex items-center gap-2 text-xs text-slate-500">Rows
        <select aria-label="Rows per page" value={size} onChange={(event) => onSizeChange(Number(event.target.value))} className="h-8 rounded-lg border border-slate-200 bg-white px-2 text-xs text-slate-700 outline-none focus:border-indigo-500">
          {[10, 20, 50, 100].map((value) => <option key={value} value={value}>{value}</option>)}
        </select>
      </label>
      <div className="flex items-center gap-1.5"><span className="mr-1 text-xs font-medium text-slate-500">Page {page + 1} of {pages}</span>
        <Button size="icon" variant="secondary" className="size-8 rounded-lg" aria-label="Previous page" disabled={page === 0} onClick={() => onPageChange(page - 1)}><ChevronLeft size={15} /></Button>
        <Button size="icon" variant="secondary" className="size-8 rounded-lg" aria-label="Next page" disabled={page + 1 >= pages} onClick={() => onPageChange(page + 1)}><ChevronRight size={15} /></Button>
      </div>
    </div>
  </div>
}
