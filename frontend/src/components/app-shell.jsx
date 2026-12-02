import { useState } from 'react'
import { Link, NavLink, Outlet, useNavigate } from 'react-router-dom'
import { Bell, ChevronDown, ClipboardCheck, Command, LayoutDashboard, LogOut, Menu, Package, Plus, Search, Truck, Users, X } from 'lucide-react'
import { Button } from './ui/button.jsx'
import { initials } from '../lib/utils.js'
import { roleHome, roleLabels } from '../routes/roles.js'
import { useAuthStore } from '../store/auth-store.js'

export function AppShell({ role }) {
  const user = useAuthStore((state) => state.user)
  const logout = useAuthStore((state) => state.logout)
  const navigate = useNavigate()
  const [menuOpen, setMenuOpen] = useState(false)
  const navigation = role === 'ADMIN'
    ? [
        { to: '/admin', label: 'Overview', icon: LayoutDashboard, end: true },
        { to: '/admin/users', label: 'User management', icon: Users },
        { to: '/admin/users/new', label: 'Create user', icon: Plus },
        { to: '/admin/parcels', label: 'Parcel monitoring', icon: Package },
      ]
    : role === 'RECEPTIONIST'
    ? [
        { to: '/receptionist', label: 'Overview', icon: LayoutDashboard, end: true },
        { to: '/receptionist/parcels', label: 'All parcels', icon: Search },
        { to: '/receptionist/parcels/new', label: 'Register parcel', icon: Plus },
        { to: '/receptionist/ready', label: 'Ready for pickup', icon: Truck },
        { to: '/receptionist/verify', label: 'Collection verification', icon: ClipboardCheck },
      ]
    : [{ to: roleHome[role], label: 'Overview', icon: LayoutDashboard, end: true }]

  const signOut = () => {
    logout()
    navigate('/login', { replace: true })
  }

  return (
    <div className="min-h-screen bg-[#f6f7f9] text-slate-900">
      {menuOpen && <button aria-label="Close navigation" className="fixed inset-0 z-30 bg-slate-950/35 lg:hidden" onClick={() => setMenuOpen(false)} />}
      <aside className={`fixed inset-y-0 left-0 z-40 flex w-[264px] flex-col border-r border-slate-200/80 bg-white px-4 pb-5 pt-6 transition-transform lg:translate-x-0 ${menuOpen ? 'translate-x-0' : '-translate-x-full'}`}>
        <div className="flex items-center justify-between px-2">
          <Link to={roleHome[role]} className="flex items-center gap-3" aria-label="ParcelPath home">
            <span className="grid size-10 place-items-center rounded-xl bg-indigo-600 text-white shadow-lg shadow-indigo-600/20"><Package size={20} strokeWidth={2.2} /></span>
            <span><span className="block text-[16px] font-extrabold tracking-tight text-slate-950">parcelpath</span><span className="block text-[10px] font-semibold uppercase tracking-[0.16em] text-slate-400">campus parcel desk</span></span>
          </Link>
          <Button size="icon" variant="ghost" className="lg:hidden" onClick={() => setMenuOpen(false)}><X size={18} /></Button>
        </div>

        <div className="mt-10 px-3 text-[10px] font-bold uppercase tracking-[0.16em] text-slate-400">Workspace</div>
        <nav className="mt-3 space-y-1" aria-label="Main navigation">
          {navigation.map(({ to, label, icon: Icon, end }) => <NavLink key={to} to={to} end={end} onClick={() => setMenuOpen(false)} className={({ isActive }) => `flex min-h-11 items-center gap-3 rounded-xl px-3 py-2 text-sm font-semibold transition ${isActive ? 'bg-indigo-50 text-indigo-700' : 'text-slate-500 hover:bg-slate-50 hover:text-slate-900'}`}>
            <Icon size={18} /> {label}
          </NavLink>)}
        </nav>

        <div className="mt-auto rounded-2xl bg-slate-50 p-4">
          <div className="flex size-9 items-center justify-center rounded-xl bg-white text-indigo-600 shadow-sm"><Command size={17} /></div>
          <p className="mt-3 text-sm font-semibold text-slate-800">Campus parcel desk</p>
          <p className="mt-1 text-xs leading-5 text-slate-500">A clearer way to keep every campus delivery moving.</p>
          <div className="mt-4 flex items-center gap-2 text-[10px] font-semibold uppercase tracking-wide text-emerald-700"><span className="size-1.5 rounded-full bg-emerald-500" /> Secure workspace</div>
        </div>
      </aside>

      <div className="min-h-screen lg:pl-[264px]">
        <header className="sticky top-0 z-20 flex h-[72px] items-center justify-between border-b border-slate-200/80 bg-white/90 px-4 backdrop-blur-xl sm:px-8">
          <div className="flex items-center gap-3">
            <Button size="icon" variant="ghost" className="lg:hidden" aria-label="Open navigation" onClick={() => setMenuOpen(true)}><Menu size={20} /></Button>
            <div className="hidden h-8 w-px bg-slate-200 sm:block lg:hidden" />
            <div><p className="text-xs font-medium text-slate-400">ParcelPath workspace</p><p className="mt-0.5 text-sm font-semibold text-slate-800">{roleLabels[role]}</p></div>
          </div>
          <div className="flex items-center gap-2 sm:gap-4">
            {role === 'STUDENT' && <div className="hidden size-9 items-center justify-center rounded-xl border border-slate-200 text-slate-500 sm:flex" title="Notifications"><Bell size={17} /></div>}
            <div className="hidden h-8 w-px bg-slate-200 sm:block" />
            <div className="flex items-center gap-2.5">
              <span className="grid size-9 place-items-center rounded-full bg-indigo-100 text-xs font-bold text-indigo-700">{initials(user?.displayName)}</span>
              <div className="hidden sm:block"><p className="max-w-40 truncate text-sm font-semibold text-slate-800">{user?.displayName || 'ParcelPath user'}</p><p className="text-[11px] text-slate-400">{roleLabels[role]}</p></div>
            </div>
            <Button size="sm" variant="ghost" className="ml-1 px-2 text-slate-500" onClick={signOut} aria-label="Sign out"><LogOut size={17} /><span className="hidden md:inline">Sign out</span><ChevronDown size={13} className="hidden md:block" /></Button>
          </div>
        </header>
        <main className="mx-auto w-full max-w-[1440px] px-4 pb-12 pt-8 sm:px-8 sm:pt-10 lg:px-10">
          <Outlet />
        </main>
      </div>
    </div>
  )
}
