import { useState } from 'react'
import { Link } from 'react-router-dom'
import { Check, Search, UserRound, UserX } from 'lucide-react'
import { getApiError } from '../../api/client.js'
import { userApi } from '../../api/endpoints.js'
import { useToast } from '../../components/toast-provider.jsx'
import { Button } from '../../components/ui/button.jsx'
import { Card, CardContent, CardHeader } from '../../components/ui/card.jsx'
import { Input } from '../../components/ui/input.jsx'
import { Modal } from '../../components/ui/modal.jsx'

const roles = ['ADMIN', 'RECEPTIONIST', 'STUDENT']

export function AdminUsersPage() {
  const [query, setQuery] = useState('')
  const [account, setAccount] = useState(null)
  const [lookupError, setLookupError] = useState('')
  const [loading, setLoading] = useState(false)
  const [pending, setPending] = useState(null)
  const [pendingRole, setPendingRole] = useState('')
  const [saving, setSaving] = useState(false)
  const [actionError, setActionError] = useState('')
  const toast = useToast()

  async function lookup(event) {
    event.preventDefault()
    const id = query.trim()
    if (!isUuid(id)) { setLookupError('Enter a valid user UUID.'); setAccount(null); return }
    setLoading(true); setLookupError(''); setAccount(null)
    try { setAccount(await userApi.get(id)) } catch (error) { setLookupError(getApiError(error)) } finally { setLoading(false) }
  }

  function confirmRoleChange(event) { setPendingRole(event.target.value); setPending('role'); setActionError('') }

  async function commitChange() {
    if (!account || !pending) return
    setSaving(true); setActionError('')
    try {
      const updated = pending === 'active'
        ? await userApi.setActive(account.id, !account.active)
        : await userApi.setRole(account.id, pendingRole)
      setAccount(updated)
      toast(pending === 'active' ? `Account ${updated.active ? 'activated' : 'deactivated'}.` : 'User role updated.')
      setPending(null)
    } catch (error) { setActionError(getApiError(error)) } finally { setSaving(false) }
  }

  const changedRole = pending === 'role'
  return <div className="animate-in">
    <div className="flex flex-col justify-between gap-5 sm:flex-row sm:items-end"><div><p className="text-xs font-bold uppercase tracking-[0.15em] text-indigo-600">User administration</p><h1 className="mt-1 text-[30px] font-semibold tracking-tight text-slate-950">User management</h1><p className="mt-2 max-w-2xl text-sm leading-6 text-slate-500">Look up a known account by UUID, then review or change its role and activation status.</p></div><Button asChild><Link to="/admin/users/new">Create user</Link></Button></div>

    <div className="mt-6 rounded-xl border border-amber-200 bg-amber-50 px-4 py-3 text-sm leading-6 text-amber-900">User Service has no user-list endpoint. This page only displays records returned by UUID lookup; a complete searchable directory requires a backend list/search API.</div>
    <Card className="mt-6"><CardHeader><h2 className="text-base font-semibold text-slate-900">Look up account</h2><p className="mt-1 text-sm text-slate-400">Paste the user UUID returned when an account was created.</p></CardHeader><CardContent className="pt-5"><form onSubmit={lookup} className="flex flex-col gap-3 sm:flex-row"><Input value={query} onChange={(event) => setQuery(event.target.value)} placeholder="xxxxxxxx-xxxx-xxxx-xxxx-xxxxxxxxxxxx" aria-label="User UUID" className="font-mono"/><Button type="submit" disabled={loading}><Search size={16}/>{loading ? 'Looking up…' : 'Find user'}</Button></form>{lookupError && <p role="alert" className="mt-3 text-sm text-rose-700">{lookupError}</p>}</CardContent></Card>

    {account && <Card className="mt-6"><CardHeader><div className="flex items-center gap-3"><span className="grid size-10 place-items-center rounded-xl bg-indigo-50 text-indigo-600"><UserRound size={19}/></span><div><h2 className="text-base font-semibold text-slate-900">Account record</h2><p className="mt-1 break-all font-mono text-xs text-slate-400">{account.id}</p></div></div></CardHeader><CardContent className="pt-5"><dl className="grid gap-x-6 gap-y-5 sm:grid-cols-2 lg:grid-cols-3"><UserField label="University ID" value={account.universityId}/><UserField label="Display name" value={account.displayName}/><UserField label="Email" value={account.email}/><UserField label="Role" value={account.role}/><UserField label="Account status" value={account.active ? 'Active' : 'Inactive'} status={account.active}/><UserField label="Created" value={formatTimestamp(account.createdAt)}/></dl>
      <div className="mt-6 flex flex-col gap-3 border-t border-slate-100 pt-5 sm:flex-row sm:items-end"><label className="block max-w-xs flex-1 text-xs font-semibold text-slate-500">Assign role<select value={account.role} onChange={confirmRoleChange} className="mt-2 h-10 w-full rounded-xl border border-slate-200 bg-white px-3 text-sm text-slate-800 outline-none focus:border-indigo-500">{roles.map((role) => <option key={role} value={role}>{roleLabel(role)}</option>)}</select></label><Button variant="secondary" onClick={() => { setPending('active'); setActionError('') }}><UserX size={15}/>{account.active ? 'Deactivate account' : 'Activate account'}</Button></div>
    </CardContent></Card>}

    {pending && <Modal title={changedRole ? 'Change user role?' : `${account.active ? 'Deactivate' : 'Activate'} account?`} description={changedRole ? `This changes ${account.displayName}'s single role to ${roleLabel(pendingRole)}.` : account.active ? 'The user will no longer be able to sign in.' : 'The user will be able to sign in again.'} onClose={() => !saving && setPending(null)} footer={<><Button type="button" variant="secondary" onClick={() => setPending(null)} disabled={saving}>Cancel</Button><Button type="button" onClick={commitChange} disabled={saving}>{saving ? 'Saving…' : 'Confirm change'}</Button></>}>
      {actionError && <p role="alert" className="text-sm text-rose-700">{actionError}</p>}
      {changedRole && <p className="text-xs leading-5 text-slate-500">Each ParcelPath account has exactly one role. Services enforce the new permissions on subsequent requests.</p>}
      {!changedRole && <p className="flex items-center gap-2 text-sm text-slate-600"><Check size={16} className="text-indigo-600"/> The backend will return the updated account state.</p>}
    </Modal>}
  </div>
}

function UserField({ label, value, status }) { return <div className="min-w-0"><dt className="text-xs font-medium text-slate-400">{label}</dt><dd className="mt-1 flex items-center gap-2 break-all text-sm font-semibold text-slate-800">{status !== undefined && <span className={`size-2 rounded-full ${status ? 'bg-emerald-500' : 'bg-slate-300'}`} />}{value || '—'}</dd></div> }
function roleLabel(role) { return role.charAt(0) + role.slice(1).toLowerCase() }
function formatTimestamp(value) { return value ? new Intl.DateTimeFormat(undefined, { dateStyle: 'medium', timeStyle: 'short' }).format(new Date(value)) : '—' }
function isUuid(value) { return /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i.test(value) }
