import { cn } from '../../lib/utils.js'

export function Card({ className, ...props }) {
  return <section className={cn('rounded-2xl border border-slate-200/80 bg-white shadow-card', className)} {...props} />
}

export function CardHeader({ className, ...props }) {
  return <div className={cn('px-5 pt-5 sm:px-6 sm:pt-6', className)} {...props} />
}

export function CardContent({ className, ...props }) {
  return <div className={cn('px-5 pb-5 sm:px-6 sm:pb-6', className)} {...props} />
}
