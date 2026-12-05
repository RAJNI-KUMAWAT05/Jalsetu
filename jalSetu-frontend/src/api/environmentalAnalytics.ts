import api from './client'

export interface Overview {
  totalPollutionReports: number
  resolvedReports: number
  pendingReports: number
  highSeverityReports: number
  waterbodiesWithRecordedActivity: number
  verifiedCleanupContributions: number
  participatingCitizens: number
  rewardCreditsIssued: number
}
export interface PollutionTrend { bucket: string; reports: number; resolved: number; unresolved: number; rejected: number }
export interface CleanupTrend { bucket: string; submitted: number; verified: number }
export interface Trends { pollution: PollutionTrend[]; cleanup: CleanupTrend[] }
export interface Breakdown { counts: Record<string, number> }
export interface ApiPage<T> { content: T[]; page: number; size: number; totalElements: number; totalPages: number }
export interface InspectionSnapshot { code: string; status: string; inspectedAt: string; findings?: string }
export interface WaterQualitySnapshot { sampleCode: string; sampledAt: string; samplingLocation: string; provenance: string; verified: boolean; simulated: boolean; measurementCount: number }
export interface WaterbodySummary {
  id: number; code: string; name: string; type: string; latitude: number; longitude: number
  pollutionReports: number; unresolvedReports: number; resolvedReports: number
  latestInspection?: InspectionSnapshot; latestWaterQuality?: WaterQualitySnapshot
}
export interface WaterbodyReport { id: number; reportCode: string; category: string; severity: string; status: string; location: string; createdAt: string }
export interface WaterbodyDetail { waterbody: WaterbodySummary; reports: WaterbodyReport[]; reportPage: number; reportSize: number; reportTotalElements: number; inspections: Array<{id:number; inspectionCode:string; status:string; createdAt:string; inspectionAt?:string; findings?:string}>; samples: Array<{sampleCode:string;sampledAt:string;samplingLocation:string;provenance:string;verified:boolean;simulated:boolean}> }
export interface HotspotReport { id:number; reportCode:string; category:string; severity:string; status:string; summary:string; location:string; latitude:number; longitude:number; waterbodyName?:string; createdAt:string; nearbyUnresolvedReports:number }

async function getData<T>(path: string, params?: Record<string, string | number | undefined>) {
  const response = await api.get(`/api/analytics/${path}`, { params })
  return response.data.data as T
}
export const environmentalAnalyticsApi = {
  overview: (params: Record<string, string | number | undefined>) => getData<Overview>('overview', params),
  trends: (params: Record<string, string | number | undefined>) => getData<Trends>('pollution-trends', params),
  cleanupImpact: (params: Record<string, string | number | undefined>) => getData<CleanupTrend[]>('cleanup-impact', params),
  severity: (params: Record<string, string | number | undefined>) => getData<Breakdown>('severity-breakdown', params),
  categories: (params: Record<string, string | number | undefined>) => getData<Breakdown>('category-breakdown', params),
  waterbodies: (params: Record<string, string | number | undefined>) => getData<ApiPage<WaterbodySummary>>('waterbodies', params),
  waterbody: (id: number, page = 0) => getData<WaterbodyDetail>(`waterbodies/${id}`, { page, size: 10 }),
  hotspots: (params: Record<string, string | number | undefined>) => getData<ApiPage<HotspotReport>>('hotspots', params),
}
