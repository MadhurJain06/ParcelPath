import { useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { ArrowLeft, UserPlus } from 'lucide-react'
import { getApiError } from '../../api/client.js'
import { userApi } from '../../api/endpoints.js'
import { useToast } from '../../components/toast-provider.jsx'
import { Button } from '../../components/ui/button.jsx'
import { Card, CardContent, CardHeader } from '../../components/ui/card.jsx'
import { Input } from '../../components/ui/input.jsx'

const initialForm = { universityId: '', email: '', displayName: '', password: '', role: 'STUDENT' }

export function AdminCreateUserPage() {
  const [form, setForm] = useState(initialForm)
  const [saving, setSaving] = useState(false)
  const [error, setError] = useState('')
  const [created, setCreated] = useState(null)
  const toast = useToast()
  const navigate = useNavigate()

  function update(event) { setForm((current) => ({ ...current, [event.target.name]: event.target.value })) }

  async function submit(event) {
    event.preventDefault()
    if (new TextEncoder().encode(form.password).length > 72) {
      setError('Password must be no more than 72 UTF-8 bytes for BCrypt.')
      return
    }
    setSaving(true)
    setError('')
    try {
      const user = await userApi.create({ ...form, universityId: form.universityId.trim(), email: form.email.trim(), displayName: form.displayName.trim() })
      setCreated(user)
      setForm(initialForm)
      toast('User account created.')
    } catch (requestError) {
      setError(getApiError(requestError))
    } finally { setSaving(false) }
  }

  if (created) return <div className="animate-in"><Link to="/admin" className="inline-flex items-center gap-2 text-sm font-semibold text-slate-500 hover:text-indigo-700"><ArrowLeft size={16}/> Back to overview</Link><Card className="mx-auto mt-7 max-w-2xl"><CardHeader><div className="grid size-11 place-items-center rounded-xl bg-emerald-50 text-emerald-600"><UserPlus size={20}/></div><h1 className="mt-4 text-xl font-semibold text-slate-950">Account created</h1><p className="mt-1 text-sm text-slate-500">The backend returned this account record.</p></CardHeader><CardContent className="pt-5"><dl className="grid gap-4 sm:grid-cols-2"><Field label="University ID" value={created.universityId}/><Field label="Name" value={created.displayName}/><Field label="Email" value={created.email}/><Field label="Role" value={created.role}/><Field label="Status" value={created.active ? 'Active' : 'Inactive'}/><Field label="User UUID" value={created.id}/></dl><div className="mt-6 flex flex-wrap gap-3"><Button onClick={() => navigate('/admin/users')}>Look up account</Button><Button variant="secondary" onClick={() => setCreated(null)}>Create another</Button></div></CardContent></Card></div>

  return <div className="animate-in"><Link to="/admin/users" className="inline-flex items-center gap-2 text-sm font-semibold text-slate-500 hover:text-indigo-700"><ArrowLeft size={16}/> Back to user management</Link><div className="mt-6"><p className="text-xs font-bold uppercase tracking-[0.15em] text-indigo-600">User administration</p><h1 className="mt-1 text-[30px] font-semibold tracking-tight text-slate-950">Create user</h1><p className="mt-2 max-w-2xl text-sm leading-6 text-slate-500">Provision a campus account with exactly one role. New accounts are active by default.</p></div>
    {error && <div role="alert" className="mt-5 rounded-xl border border-rose-200 bg-rose-50 px-4 py-3 text-sm text-rose-700">{error}</div>}
    <Card className="mt-6 max-w-3xl"><CardHeader><h2 className="text-base font-semibold text-slate-900">Account details</h2><p className="mt-1 text-sm text-slate-400">Fields and validation match User Service.</p></CardHeader><CardContent className="pt-5"><form onSubmit={submit} className="grid gap-5 sm:grid-cols-2">
      <FormField label="University ID" name="universityId" value={form.universityId} onChange={update} maxLength={64} required autoComplete="off"/>
      <FormField label="Email" name="email" type="email" value={form.email} onChange={update} maxLength={254} required autoComplete="email"/>
      <FormField label="Display name" name="displayName" value={form.displayName} onChange={update} maxLength={160} required autoComplete="name"/>
      <FormField label="Initial password" name="password" type="password" value={form.password} onChange={update} maxLength={72} required autoComplete="new-password" helper="Maximum 72 characters for BCrypt."/>
      <label className="block text-sm font-semibold text-slate-700">Role<select name="role" value={form.role} onChange={update} className="mt-2 h-11 w-full rounded-xl border border-slate-200 bg-white px-3 text-sm outline-none focus:border-indigo-500 focus:ring-4 focus:ring-indigo-500/10"><option value="ADMIN">Admin</option><option value="RECEPTIONIST">Receptionist</option><option value="STUDENT">Student</option></select></label>
      <div className="flex items-end"><Button type="submit" disabled={saving} className="w-full sm:w-auto">{saving ? 'Creating…' : 'Create account'}</Button></div>
    </form></CardContent></Card>
  </div>
}

function FormField({ label, name, value, onChange, helper, ...props }) { return <label className="block text-sm font-semibold text-slate-700">{label}<Input name={name} value={value} onChange={onChange} className="mt-2" {...props}/>{helper && <span className="mt-1 block text-xs font-normal text-slate-400">{helper}</span>}</label> }
function Field({ label, value }) { return <div className="min-w-0"><dt className="text-xs font-medium text-slate-400">{label}</dt><dd className="mt-1 break-all text-sm font-semibold text-slate-800">{value ?? '—'}</dd></div> }
