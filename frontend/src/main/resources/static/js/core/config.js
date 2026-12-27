export const endpoints = {
    dashboard: { title: 'Dashboard', url: '/api/admin/dashboard' },
    user: { title: 'User', url: '/api/admin/users', cols: ['userId', 'username', 'fullName', 'email', 'roleLabel', 'lastLoginAt', 'isActive'] },
    role: { title: 'Role', url: '/api/admin/roles', cols: ['roleId', 'roleCode', 'roleName', 'allowWebLogin', 'roleMenusSummary'] },
    auditLog: { title: 'Audit Log', url: '/api/admin/audit-logs', cols: ['auditId', 'username', 'action', 'entityName', 'entityId', 'reason', 'createdAt'] }
};

export const PAGINATED_LABELS = {
    user: 'Pengguna',
    role: 'Role',
    auditLog: 'Audit Log'
};

export const EDITABLE_TABS = ['user'];

export const DAY_LABELS = [
    { val: '1', label: 'Sen' },
    { val: '2', label: 'Sel' },
    { val: '3', label: 'Rab' },
    { val: '4', label: 'Kam' },
    { val: '5', label: 'Jum' },
    { val: '6', label: 'Sab' },
    { val: '7', label: 'Min' }
];

export const FILTER_BAR_IDS = {
    user: 'userFilterBar'
};
