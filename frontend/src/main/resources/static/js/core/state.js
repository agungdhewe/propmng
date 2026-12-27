export const state = {
    currentTab: 'dashboard',
    currentRows: [],
    isAdmin: false,
    userRoleCode: '',
    editingCrudMode: false,
    tabPageState: {
        user: { page: 0, size: 15 },
        role: { page: 0, size: 15 },
        auditLog: { page: 0, size: 15 }
    }
};

export function resetTabPage(tab) {
    if (state.tabPageState[tab]) {
        state.tabPageState[tab].page = 0;
    }
}
