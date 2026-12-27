import { state } from './state.js';

export async function loadMe() {
    const res = await fetch('/api/admin/me');
    if (!res.ok) return null;
    const me = await res.json();
    state.isAdmin = Boolean(me.isAdmin);
    state.userRoleCode = me.roleCode || '';
    return me;
}
