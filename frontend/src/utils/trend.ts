import type { TrendPoint } from '@/api/prediction'

/** 聚合后的趋势点（period 唯一、按时间升序） */
export interface AggregatedPoint {
  period: string
  value: number
}

/**
 * 趋势点聚合：同一条快照可能合并了多批次预测结果，
 * 同一 period 出现多次时取均值，避免直接累加导致数值虚高；
 * 结果按 period 字典序升序（period 形如 2026-02 / 2026-02-01，可直接排序）。
 * 仅做聚合，不生成、不补齐任何数值。
 */
export function aggregateTrend(points: TrendPoint[] | null | undefined): AggregatedPoint[] {
  if (!points || !points.length) return []
  const bucket = new Map<string, { sum: number; count: number }>()
  for (const p of points) {
    if (!p || !p.period) continue
    const prev = bucket.get(p.period) || { sum: 0, count: 0 }
    prev.sum += Number(p.value) || 0
    prev.count += 1
    bucket.set(p.period, prev)
  }
  return Array.from(bucket.entries())
    .map(([period, b]) => ({ period, value: Number((b.sum / b.count).toFixed(2)) }))
    .sort((a, b) => a.period.localeCompare(b.period))
}
