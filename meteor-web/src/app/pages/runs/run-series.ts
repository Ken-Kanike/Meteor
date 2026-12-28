import { SecondMetrics } from '../../core/models';

/** Per-second totals, in time order, ready for the charts. */
export interface RunSeries {
  labels: string[];
  p50: number[];
  p95: number[];
  p99: number[];
  rps: number[];
  errorPercent: number[];
}

/**
 * Merges rows into a time series of the ALL label. A second sent twice keeps its newest copy, which matches how
 * the api stores retries.
 */
export function toSeries(rows: SecondMetrics[]): RunSeries {
  const bySecond = new Map<number, SecondMetrics>();
  for (const row of rows) {
    if (row.label === 'ALL') {
      bySecond.set(row.epochSecond, row);
    }
  }
  const seconds = [...bySecond.keys()].sort((a, b) => a - b);
  const start = seconds[0] ?? 0;
  const ordered = seconds.map((s) => bySecond.get(s)!);
  return {
    labels: seconds.map((s) => String(s - start)),
    p50: ordered.map((r) => r.p50Ms),
    p95: ordered.map((r) => r.p95Ms),
    p99: ordered.map((r) => r.p99Ms),
    rps: ordered.map((r) => r.samples),
    errorPercent: ordered.map((r) => (r.samples === 0 ? 0 : Math.round((r.errors * 1000) / r.samples) / 10)),
  };
}
