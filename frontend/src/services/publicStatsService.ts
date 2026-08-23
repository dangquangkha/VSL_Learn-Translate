import axios, { type AxiosRequestConfig } from 'axios'
import apiClient from './apiClient'

// EARS[FR-014, FR-018, FR-026] — Typed, consent-scoped public statistics boundary.

export interface ClassCount {
  labelId: number
  code: string
  count: number
}

export interface DistributionCount {
  key: string
  count: number
}

export interface SubjectAccuracy {
  evaluationAlias: string
  split: string
  top1Accuracy: number
  top3Accuracy: number
  sampleCount: number
}

export interface MetadataAccuracy {
  key: string
  accuracy: number
  sampleCount: number
}

export interface ActiveModelEvaluation {
  semver: string
  top1AccuracyTestA: number | null
  top3AccuracyTestA: number | null
  top1AccuracyTestB: number | null
  top3AccuracyTestB: number | null
  browserLatencyMs: number
  throughputPredictionsPerSecond: number
  modelSizeBytes: number
  quantization: string
  goldenSampleCount: number
  goldenMaxLogitDiff: number
  perSubjectAccuracy: SubjectAccuracy[]
  accuracyByMetadata: Record<string, MetadataAccuracy[]>
  knownLimitations: string[]
}

export interface PublicStats {
  scope: string
  generatedAt: string
  totalClips: number
  acceptedClips: number
  rejectedClips: number
  needsReviewClips: number
  pendingClips: number
  totalContributors: number
  totalClasses: number
  averageClipsPerContributor: number
  rejectionRate: number
  clipsPerClass: ClassCount[]
  metadataDistribution: Record<string, DistributionCount[]>
  modelEvaluationStatus: string
  publishedTestSubjectCount: number
  withheldTestSubjectCount: number
  activeModelEvaluation: ActiveModelEvaluation | null
}

export interface PublicStatsError {
  code: string
  message: string
  correlationId?: string
}

interface RequestOptions {
  signal?: AbortSignal
}

function requestConfig({ signal }: RequestOptions = {}): AxiosRequestConfig {
  return signal ? { signal } : {}
}

function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null
}

function contractError(detail: string): PublicStatsError {
  return {
    code: 'STATS_CONTRACT_INVALID',
    message: `Máy chủ trả về số liệu công khai không hợp lệ (${detail}). Vui lòng thử lại sau.`,
  }
}

function validatePublicStats(value: unknown): PublicStats {
  if (!isRecord(value)) {
    throw contractError('payload không phải object')
  }
  if (value.scope !== 'PUBLIC_CONSENTED' || typeof value.generatedAt !== 'string') {
    throw contractError('scope không phải PUBLIC_CONSENTED hoặc thiếu generatedAt')
  }
  if (!Array.isArray(value.clipsPerClass)) {
    throw contractError('clipsPerClass không phải array')
  }
  if (value.clipsPerClass.some((entry) => !isRecord(entry))) {
    throw contractError('clipsPerClass chứa phần tử không hợp lệ')
  }
  if (!isRecord(value.metadataDistribution)) {
    throw contractError('metadataDistribution không phải object')
  }
  for (const [axis, entries] of Object.entries(value.metadataDistribution)) {
    if (!Array.isArray(entries) || entries.some((entry) => !isRecord(entry))) {
      throw contractError(`metadataDistribution.${axis} không hợp lệ`)
    }
  }

  const evaluation = value.activeModelEvaluation
  if (evaluation !== undefined && evaluation !== null && !isRecord(evaluation)) {
    throw contractError('activeModelEvaluation không hợp lệ')
  }
  if (isRecord(evaluation)) {
    if ('perSubjectAccuracy' in evaluation) {
      if (!Array.isArray(evaluation.perSubjectAccuracy)
        || evaluation.perSubjectAccuracy.some((entry) => !isRecord(entry))) {
        throw contractError('perSubjectAccuracy không hợp lệ')
      }
    }
    if ('accuracyByMetadata' in evaluation) {
      if (!isRecord(evaluation.accuracyByMetadata)) {
        throw contractError('accuracyByMetadata không phải object')
      }
      for (const [axis, entries] of Object.entries(evaluation.accuracyByMetadata)) {
        if (!Array.isArray(entries) || entries.some((entry) => !isRecord(entry))) {
          throw contractError(`accuracyByMetadata.${axis} không hợp lệ`)
        }
      }
    }
    if ('knownLimitations' in evaluation) {
      if (!Array.isArray(evaluation.knownLimitations)
        || evaluation.knownLimitations.some((entry) => typeof entry !== 'string')) {
        throw contractError('knownLimitations không hợp lệ')
      }
    }
  }
  return value as unknown as PublicStats
}

export function getPublicStatsError(error: unknown): PublicStatsError {
  if (axios.isAxiosError(error)) {
    const payload: unknown = error.response?.data
    if (isRecord(payload)) {
      const code = typeof payload.code === 'string' ? payload.code : undefined
      const message = typeof payload.message === 'string' ? payload.message : undefined
      const correlationId =
        typeof payload.correlationId === 'string' ? payload.correlationId : undefined
      if (code && message) return { code, message, correlationId }
    }

    const status = error.response?.status
    return {
      code: status ? `HTTP_${status}` : 'NETWORK_ERROR',
      message: status
        ? 'Máy chủ chưa thể cung cấp số liệu công khai. Vui lòng thử lại sau.'
        : 'Không thể kết nối máy chủ để tải số liệu công khai.',
    }
  }

  if (isRecord(error)) {
    const code = typeof error.code === 'string' ? error.code : undefined
    const message = typeof error.message === 'string' ? error.message : undefined
    const correlationId = typeof error.correlationId === 'string' ? error.correlationId : undefined
    if (code && message) return { code, message, correlationId }
  }

  return {
    code: 'CLIENT_ERROR',
    message: 'Không thể hiển thị số liệu công khai lúc này.',
  }
}

export const publicStatsService = {
  async getPublicStats(options?: RequestOptions): Promise<PublicStats> {
    const response = await apiClient.get<PublicStats>(
      '/api/stats/public',
      requestConfig(options),
    )
    return validatePublicStats(response.data)
  },
}
