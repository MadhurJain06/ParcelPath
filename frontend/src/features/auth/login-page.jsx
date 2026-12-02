import { useEffect, useState } from 'react'
import { ArrowRight, Eye, EyeOff, LockKeyhole, Package, ShieldCheck, Sparkles } from 'lucide-react'
import { useNavigate } from 'react-router-dom'
import { authApi } from '../../api/endpoints.js'
import { getApiError } from '../../api/client.js'
import { Button } from '../../components/ui/button.jsx'
import { Input } from '../../components/ui/input.jsx'
import { roleHome } from '../../routes/roles.js'
import { useAuthStore } from '../../store/auth-store.js'

export function LoginPage() {
  const navigate = useNavigate()
  const setSession = useAuthStore((state) => state.setSession)
  const logout = useAuthStore((state) => state.logout)
  const existingSession = useAuthStore((state) => state.accessToken)
  const expiresAt = useAuthStore((state) => state.expiresAt)
  const existingRole = useAuthStore((state) => state.user?.role)
  const [universityId, setUniversityId] = useState('')
  const [password, setPassword] = useState('')
  const [showPassword, setShowPassword] = useState(false)
  const [submitting, setSubmitting] = useState(false)
  const [error, setError] = useState('')

  useEffect(() => {
    if (existingSession && expiresAt > Date.now() && roleHome[existingRole]) navigate(roleHome[existingRole], { replace: true })
    else if (existingSession) logout()
  }, [existingSession, expiresAt, existingRole, navigate, logout])

  async function handleSubmit(event) {
    event.preventDefault()
    setError('')
    setSubmitting(true)
    try {
      const auth = await authApi.login({ universityId: universityId.trim(), password })
      if (!auth.accessToken || !auth.user?.id || !roleHome[auth.user?.role] || !Number.isFinite(auth.expiresIn)) {
        throw new Error('The login response did not match the expected authentication contract.')
      }
      setSession(auth)
      navigate(roleHome[auth.user.role], { replace: true })
    } catch (requestError) {
      setError(requestError.message?.startsWith('The login response') ? requestError.message : getApiError(requestError))
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <main className="login-page min-h-screen bg-white lg:grid lg:grid-cols-[1.05fr_0.95fr]">
      <section className="relative hidden overflow-hidden bg-slate-950 px-12 py-10 text-white lg:flex lg:flex-col xl:px-20">
        <div className="absolute inset-0 login-grid opacity-20" />
        <div className="absolute -right-28 top-20 size-[480px] rounded-full bg-indigo-600/30 blur-[100px]" />
        <div className="absolute -bottom-36 -left-32 size-[420px] rounded-full bg-cyan-500/20 blur-[110px]" />
        <div className="relative flex items-center gap-3"><span className="grid size-10 place-items-center rounded-xl bg-white/10 ring-1 ring-white/15"><Package size={20} /></span><span className="text-lg font-bold tracking-tight">parcelpath</span></div>
        <div className="relative my-auto max-w-xl pb-10">
          <div className="inline-flex items-center gap-2 rounded-full border border-white/10 bg-white/[0.06] px-3 py-1.5 text-xs font-medium text-indigo-100"><Sparkles size={14} /> Campus deliveries, in sync</div>
          <h1 className="mt-7 text-5xl font-semibold leading-[1.12] tracking-[-0.04em] xl:text-[58px]">Every parcel has a <span className="text-indigo-300">place.</span></h1>
          <p className="mt-6 max-w-md text-base leading-7 text-slate-300">A calmer, more connected way to manage campus deliveries from arrival to collection.</p>
          <div className="mt-12 grid max-w-md grid-cols-2 gap-3">
            {[['01', 'Received with care'], ['02', 'Ready when you are']].map(([number, label]) => <div key={number} className="rounded-2xl border border-white/10 bg-white/[0.04] p-4"><p className="text-[11px] font-semibold tracking-[0.15em] text-indigo-300">{number}</p><p className="mt-3 text-sm font-medium text-slate-200">{label}</p></div>)}
          </div>
        </div>
        <div className="relative flex items-center gap-2 text-xs text-slate-400"><ShieldCheck size={15} className="text-emerald-400" /> Secure access for your campus community</div>
      </section>

      <section className="flex min-h-screen flex-col px-5 py-7 sm:px-10 lg:px-12 xl:px-20">
        <div className="flex items-center gap-2 text-base font-bold tracking-tight text-slate-900 lg:hidden"><span className="grid size-9 place-items-center rounded-xl bg-indigo-600 text-white"><Package size={18} /></span> parcelpath</div>
        <div className="mx-auto flex w-full max-w-[420px] flex-1 flex-col justify-center py-12">
          <div className="mb-8"><p className="text-xs font-bold uppercase tracking-[0.16em] text-indigo-600">Welcome back</p><h2 className="mt-3 text-3xl font-semibold tracking-tight text-slate-950">Sign in to ParcelPath</h2><p className="mt-2 text-sm leading-6 text-slate-500">Use your university account to continue to your workspace.</p></div>
          <form onSubmit={handleSubmit} className="space-y-5">
            <div><label htmlFor="universityId" className="mb-2 block text-sm font-semibold text-slate-700">University ID</label><Input id="universityId" name="universityId" autoComplete="username" autoCapitalize="none" spellCheck="false" maxLength={64} placeholder="e.g. s123456" value={universityId} onChange={(event) => setUniversityId(event.target.value)} required /></div>
            <div><div className="mb-2 flex items-center justify-between"><label htmlFor="password" className="text-sm font-semibold text-slate-700">Password</label></div><div className="relative"><Input id="password" name="password" type={showPassword ? 'text' : 'password'} autoComplete="current-password" maxLength={256} placeholder="Enter your password" value={password} onChange={(event) => setPassword(event.target.value)} className="pr-12" required /><button type="button" className="absolute inset-y-0 right-0 grid w-12 place-items-center text-slate-400 hover:text-slate-700" onClick={() => setShowPassword((visible) => !visible)} aria-label={showPassword ? 'Hide password' : 'Show password'}>{showPassword ? <EyeOff size={17} /> : <Eye size={17} />}</button></div></div>
            {error && <div role="alert" className="rounded-xl border border-rose-200 bg-rose-50 px-4 py-3 text-sm leading-5 text-rose-700">{error}</div>}
            <Button type="submit" className="mt-2 w-full" disabled={submitting || !universityId.trim() || !password}>{submitting ? <><span className="size-4 animate-spin rounded-full border-2 border-white/40 border-t-white" /> Signing in…</> : <>Continue <ArrowRight size={16} /></>}</Button>
          </form>
          <div className="mt-7 flex items-start gap-3 rounded-xl bg-slate-50 p-4"><LockKeyhole size={17} className="mt-0.5 shrink-0 text-slate-500" /><p className="text-xs leading-5 text-slate-500">Your session is kept in this browser tab and expires automatically. Need access? Contact your campus administrator.</p></div>
        </div>
        <footer className="text-center text-[11px] text-slate-400">ParcelPath · Campus parcel management</footer>
      </section>
    </main>
  )
}
