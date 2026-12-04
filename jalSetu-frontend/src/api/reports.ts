import api from './client'

export interface ReportResponse {
  id: number; reportCode: string; reporterName: string; reporterId: number
  category: string; severity: string; status: string; description: string
  locationText: string; latitude: number; longitude: number
  waterBodyId: number | null; waterBodyName: string | null
  assignedOfficerId: number | null; assignedOfficerName: string | null
  rejectionReason: string | null; isIllustrative: boolean
  images: { id: number; fileName: string; originalFileName: string; url: string }[]
  createdAt: string; updatedAt: string
}

export interface ReportListParams {
  page?: number; size?: number; search?: string; status?: string; category?: string
  severity?: string; fromDate?: string; toDate?: string; sortBy?: string; sortDir?: string
}

export interface PageResponse<T> {
  content: T[]; page: number; size: number
  totalElements: number; totalPages: number; last: boolean
}

export const reportApi = {
  create(formData: FormData, config?: any) {
    return api.post<{ data: ReportResponse }>('/api/reports', formData, config)
  },
  list(params?: ReportListParams) {
    return api.get<{ data: PageResponse<ReportResponse> }>('/api/reports', { params })
  },
  getById(id: number) {
    return api.get<{ data: ReportResponse }>(`/api/reports/${id}`)
  },
  getByCode(code: string) {
    return api.get<{ data: ReportResponse }>(`/api/reports/code/${code}`)
  },
  updateStatus(id: number, data: { status: string; rejectionReason?: string; assignedOfficerId?: number; remarks?: string }) {
    return api.patch<{ data: ReportResponse }>(`/api/reports/${id}/status`, data)
  },
  getHistory(id: number) {
    return api.get(`/api/reports/${id}/history`)
  },
}
