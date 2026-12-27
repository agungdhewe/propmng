import { DAY_LABELS } from './config.js';

export function escapeHtml(str) {
    if (str == null) return '';
    return String(str)
        .replace(/&/g, '&amp;')
        .replace(/</g, '&lt;')
        .replace(/>/g, '&gt;')
        .replace(/"/g, '&quot;')
        .replace(/'/g, '&#39;');
}

export function formatNumberComma(val) {
    return Number(val || 0).toLocaleString('en-US', { minimumFractionDigits: 0, maximumFractionDigits: 0 });
}

export function formatRelativeLogin(val) {
    if (!val) return '<span class="text-muted">Belum pernah</span>';
    const dt = new Date(val);
    if (Number.isNaN(dt.getTime())) return escapeHtml(val);
    const diffMs = Math.max(0, Date.now() - dt.getTime());
    const diffMin = Math.floor(diffMs / 60000);
    if (diffMin < 1) return 'Baru saja';
    if (diffMin < 60) return `${diffMin} menit lalu`;
    const diffHours = Math.floor(diffMin / 60);
    if (diffHours < 24) return `${diffHours} jam lalu`;
    const diffDays = Math.floor(diffHours / 24);
    return `${diffDays} hari lalu`;
}

export function formatValidDays(validDays) {
    if (!validDays) return 'Setiap hari';
    const labels = String(validDays).split(',').map(v => DAY_LABELS.find(d => d.val === v.trim())?.label || v).filter(Boolean);
    return labels.length === 7 ? 'Setiap hari' : labels.join(', ');
}

export function formatCell(col, val, row) {
    if (col === 'isActive') {
        return val ? '<span class="badge bg-success">Aktif</span>' : '<span class="badge bg-secondary">Nonaktif</span>';
    }
    if (col === 'lastLoginAt') {
        return formatRelativeLogin(val);
    }
    if (col === 'createdAt' || col === 'updatedAt') {
        return val ? escapeHtml(String(val).replace('T', ' ').substring(0, 19)) : '-';
    }
    return val ?? '-';
}
