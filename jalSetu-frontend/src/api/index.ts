export { default as api, API_BASE_URL, apiErrorMessage } from './client'
export { authApi, saveAuth, clearAuth, getStoredUser, isLoggedIn } from './auth'
export type { AuthResponse, UserProfile } from './auth'
export { reportApi } from './reports'
export type { ReportResponse, PageResponse } from './reports'
export {
  dashboardApi, gisApi, waterQualityApi, hotspotApi,
  inspectionApi, actionApi, reportResolutionApi, notificationApi, cleanupApi, userApi, waterBodyApi,
} from './services'
