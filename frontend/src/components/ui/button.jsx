import { Slot } from '@radix-ui/react-slot'
import { cva } from 'class-variance-authority'
import { cn } from '../../lib/utils.js'

const buttonStyles = cva('inline-flex items-center justify-center gap-2 whitespace-nowrap rounded-xl text-sm font-semibold transition-colors focus-visible:outline-none focus-visible:ring-4 focus-visible:ring-indigo-500/15 disabled:pointer-events-none disabled:opacity-55', {
  variants: {
    variant: {
      primary: 'bg-indigo-600 text-white shadow-sm hover:bg-indigo-700',
      secondary: 'border border-slate-200 bg-white text-slate-700 hover:bg-slate-50',
      ghost: 'text-slate-600 hover:bg-slate-100 hover:text-slate-950',
    },
    size: {
      default: 'h-11 px-4',
      sm: 'h-9 rounded-lg px-3 text-xs',
      icon: 'size-10',
    },
  },
  defaultVariants: { variant: 'primary', size: 'default' },
})

export function Button({ className, variant, size, asChild = false, ...props }) {
  const Component = asChild ? Slot : 'button'
  return <Component className={cn(buttonStyles({ variant, size }), className)} {...props} />
}
