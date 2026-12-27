import { initCrudForm } from './core/crud.js';
import { loadTab } from './core/router.js';
import { state } from './core/state.js';

function getCookie(name) {
    const prefix = `${name}=`;
    return document.cookie
        .split(';')
        .map(part => part.trim())
        .find(part => part.startsWith(prefix))
        ?.slice(prefix.length) ?? '';
}

function installCsrfFetchInterceptor() {
    const originalFetch = window.fetch.bind(window);
    window.fetch = (input, init = {}) => {
        const method = (init.method || 'GET').toUpperCase();
        if (!['GET', 'HEAD', 'OPTIONS', 'TRACE'].includes(method)) {
            const csrfToken = decodeURIComponent(getCookie('XSRF-TOKEN'));
            if (csrfToken) {
                const headers = new Headers(init.headers || {});
                if (!headers.has('X-XSRF-TOKEN')) {
                    headers.set('X-XSRF-TOKEN', csrfToken);
                }
                init = { ...init, headers };
            }
        }
        return originalFetch(input, { credentials: 'same-origin', ...init });
    };
}

async function loadSessionInfo() {
    const badge = document.getElementById('currentUserBadge');
    const logoutBtn = document.getElementById('logoutBtn');
    try {
        const res = await fetch('/api/auth/me');
        if (res.status === 401) {
            if (badge) badge.textContent = 'Belum masuk';
            return false;
        }
        if (!res.ok) return false;
        const me = await res.json();
        state.isAdmin = Array.isArray(me.roles) && me.roles.includes('SYS_ADMIN');
        state.userRoleCode = Array.isArray(me.roles) && me.roles.length > 0 ? me.roles[0] : '';
        if (badge) {
            badge.textContent = me.fullName || me.username || 'Pengguna';
        }
        if (logoutBtn) {
            logoutBtn.classList.remove('d-none');
            logoutBtn.addEventListener('click', async () => {
                await fetch('/api/auth/logout', { method: 'POST' });
                window.location.reload();
            });
        }
        return true;
    } catch {
        if (badge) badge.textContent = 'Sesi tidak tersedia';
        return false;
    }
}

function bindNavigation() {
    document.querySelectorAll('#adminTabs .nav-link').forEach(btn => {
        btn.addEventListener('click', () => {
            const tab = btn.dataset.tab;
            if (tab) loadTab(tab);
        });
    });
}

document.addEventListener('DOMContentLoaded', async () => {
    installCsrfFetchInterceptor();
    bindNavigation();
    initCrudForm();
    const authenticated = await loadSessionInfo();
    if (authenticated) {
        await loadTab(state.currentTab || 'dashboard');
    } else {
        const content = document.getElementById('content');
        if (content) {
            content.innerHTML = '<div class="p-4 text-center text-muted">Silakan login untuk mengakses sistem Property Management.</div>';
        }
    }
});
