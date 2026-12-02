import { createContext, useCallback, useContext, useState } from 'react'
import { CheckCircle2, CircleAlert, X } from 'lucide-react'
import { Button } from './ui/button.jsx'

const ToastContext = createContext(null)

export function ToastProvider({ children }) {
  const [toasts, setToasts] = useState([])
  const dismiss = useCallback((id) => setToasts((items) => items.filter((item) => item.id !== id)), [])
  const toast = useCallback((message, tone = 'success') => {
    const id = crypto.randomUUID()
    setToasts((items) => [...items, { id, message, tone }])
    window.setTimeout(() => dismiss(id), 5000)
  }, [dismiss])

  return <ToastContext.Provider value={toast}>
    {children}
    <div className="fixed bottom-4 right-4 z-[100] flex w-[min(92vw,380px)] flex-col gap-2" aria-live="polite" aria-relevant="additions">
      {toasts.map(({ id, message, tone }) => <div key={id} role={tone === 'error' ? 'alert' : 'status'} className={`flex items-start gap-3 rounded-xl border bg-white p-4 shadow-xl ${tone === 'error' ? 'border-rose-200' : 'border-emerald-200'}`}>
        {tone === 'error' ? <CircleAlert size={18} className="mt-0.5 shrink-0 text-rose-600" /> : <CheckCircle2 size={18} className="mt-0.5 shrink-0 text-emerald-600" />}
        <p className="flex-1 text-sm leading-5 text-slate-700">{message}</p>
        <Button size="icon" variant="ghost" className="-mr-2 -mt-2 size-8" aria-label="Dismiss notification" onClick={() => dismiss(id)}><X size={15} /></Button>
      </div>)}
    </div>
  </ToastContext.Provider>
}

export function useToast() {
  const context = useContext(ToastContext)
  if (!context) throw new Error('useToast must be used inside ToastProvider.')
  return context
}
