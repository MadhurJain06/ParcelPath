import { useEffect, useRef } from 'react'
import { X } from 'lucide-react'
import { Button } from './button.jsx'

export function Modal({ title, description, onClose, children, footer }) {
  const dialog = useRef(null)

  useEffect(() => {
    const element = dialog.current
    if (!element) return undefined
    if (!element.open) element.showModal()
    const closeOnEscape = (event) => {
      if (event.key === 'Escape') onClose()
    }
    element.addEventListener('keydown', closeOnEscape)
    return () => element.removeEventListener('keydown', closeOnEscape)
  }, [onClose])

  return <dialog ref={dialog} className="parcel-modal" onCancel={(event) => { event.preventDefault(); onClose() }} onClick={(event) => { if (event.target === dialog.current) onClose() }}>
    <div className="flex items-start justify-between gap-4 border-b border-slate-100 px-5 py-4 sm:px-6">
      <div><h2 className="text-base font-semibold text-slate-950">{title}</h2>{description && <p className="mt-1 text-sm leading-5 text-slate-500">{description}</p>}</div>
      <Button type="button" size="icon" variant="ghost" className="-mr-2 -mt-1 size-8 shrink-0" aria-label="Close dialog" onClick={onClose}><X size={17} /></Button>
    </div>
    <div className="px-5 py-5 sm:px-6">{children}</div>
    {footer && <div className="flex flex-col-reverse gap-2 border-t border-slate-100 bg-slate-50/80 px-5 py-4 sm:flex-row sm:justify-end sm:px-6">{footer}</div>}
  </dialog>
}
