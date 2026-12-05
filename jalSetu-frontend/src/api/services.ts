import api from './client'

export const dashboardApi = {
  overview() {
    return api.get<{ data: Record<string, any> }>('/api/dashboard')
  },
  kpis() {
    return api.get<{ data: Record<string, string> }>('/api/dashboard/kpis')
  },
  trends(days = 7) {
    return api.get<{ data: { d: string; date: string; reports: number; inspections: number }[] }>('/api/dashboard/trends', { params: { days } })
  },
  citizen() { return api.get('/api/dashboard/citizen') },
  officer() { return api.get('/api/dashboard/officer') },
}

export const gisApi = {
  waterbodies() { return api.get('/api/gis/waterbodies') },
  reports(params?: Record<string, any>) { return api.get('/api/gis/reports', { params }) },
  nearby(latitude: number, longitude: number, radiusKm: number, page = 0, size = 200) {
    return api.get('/api/gis/nearby', { params: { lat: latitude, lng: longitude, radiusKm, page, size } })
  },
  samplingPoints() { return api.get('/api/gis/sampling-points') },
  hotspots() { return api.get('/api/gis/hotspots') },
  inspections() { return api.get('/api/gis/inspections') },
  allLayers() { return api.get('/api/gis/all-layers') },
}

export const waterQualityApi = {
  list(params?: Record<string, any>) { return api.get('/api/water-quality', { params }) },
  latest() { return api.get('/api/water-quality/latest') },
  getById(id: number) { return api.get(`/api/water-quality/${id}`) },
  trends(waterBodyId: number) { return api.get(`/api/water-quality/trends/${waterBodyId}`) },
  dataSources() { return api.get('/api/water-quality/data-sources') },
  create(data: any) { return api.post('/api/water-quality', data) },
  verify(id: number) { return api.patch(`/api/water-quality/${id}/verify`) },
}

export const hotspotApi = {
  list() { return api.get('/api/hotspots') },
  stats() { return api.get('/api/hotspots/stats') },
  recalculate() { return api.post('/api/hotspots/recalculate') },
}

export const inspectionApi = {
  create(data: any) { return api.post('/api/inspections', data) },
  list(params?: Record<string, any>) { return api.get('/api/inspections', { params }) },
  getById(id: number) { return api.get(`/api/inspections/${id}`) },
  update(id: number, data: any) { return api.patch(`/api/inspections/${id}`, data) },
  uploadEvidence(id: number, formData: FormData, config?: any) {
    return api.post(`/api/inspections/${id}/evidence`, formData, config)
  },
  getEvidence(id: number) { return api.get(`/api/inspections/${id}/evidence`) },
}

export const actionApi = {
  create(data: any) { return api.post('/api/actions', data) },
  list(params?: Record<string, any>) { return api.get('/api/actions', { params }) },
  getById(id: number) { return api.get(`/api/actions/${id}`) },
  update(id: number, data: any) { return api.patch(`/api/actions/${id}`, data) },
  uploadEvidence(id: number, formData: FormData, config?: any) { return api.post(`/api/actions/${id}/evidence`, formData, config) },
  getEvidence(id: number) { return api.get(`/api/actions/${id}/evidence`) },
}

export const reportResolutionApi = {
  request(id: number, resolutionSummary: string) {
    return api.post(`/api/reports/${id}/resolution-request`, { resolutionSummary })
  },
  uploadEvidence(id: number, formData: FormData, config?: any) {
    return api.post(`/api/reports/${id}/resolution-evidence`, formData, config)
  },
  approve(id: number, resolutionSummary: string) {
    return api.post(`/api/reports/${id}/resolve`, { resolutionSummary })
  },
  reject(id: number, reviewNotes: string) {
    return api.post(`/api/reports/${id}/resolution-reject`, { reviewNotes })
  },
}

export const notificationApi = {
  list(params?: Record<string, any>) { return api.get('/api/notifications', { params }) },
  unreadCount() { return api.get('/api/notifications/unread-count') },
  markRead(id: number) { return api.patch(`/api/notifications/${id}/read`) },
  markAllRead() { return api.patch('/api/notifications/read-all') },
}

export const cleanupApi = {
  submit(formData: FormData, config?: any) { return api.post('/api/cleanup-contributions', formData, config) },
  list() { return api.get('/api/cleanup-contributions') },
  review(id: number, data: { status: 'APPROVED' | 'REJECTED'; reviewNotes?: string }) {
    return api.patch(`/api/cleanup-contributions/${id}/review`, data)
  },
  assign(id: number, officerId: number) {
    return api.patch(`/api/cleanup-contributions/${id}/assignment`, { officerId })
  },
  history(id: number) { return api.get(`/api/cleanup-contributions/${id}/history`) },
  rewardHistory() { return api.get('/api/cleanup-contributions/rewards/history') },
}

export const userApi = {
  getMe() { return api.get('/api/users/me') },
  updateMe(data: { fullName: string; phone?: string }) { return api.put('/api/users/me', data) },
  list(params?: Record<string, any>) { return api.get('/api/users', { params }) },
  officers() { return api.get('/api/users/officers') },
  updateRole(id: number, data: { role: string }) { return api.patch(`/api/users/${id}/role`, data) },
  updateStatus(id: number, data: { active: boolean }) { return api.patch(`/api/users/${id}/status`, data) },
}

export const waterBodyApi = {
  list() { return api.get('/api/water-bodies') },
  getById(id: number) { return api.get(`/api/water-bodies/${id}`) },
}
