import { SecondMetrics } from '../../core/models';
import { toSeries } from './run-series';

function row(second: number, samples: number, errors: number, p95: number, label = 'ALL'): SecondMetrics {
  return { epochSecond: 1000 + second, label, samples, errors, p50Ms: p95 / 2, p90Ms: p95, p95Ms: p95, p99Ms: p95 + 5, maxMs: p95 + 10, bytes: 0 };
}

describe('toSeries', () => {
  it('orders seconds from the start, keeps the newest copy of a second and ignores other labels', () => {
    const series = toSeries([row(2, 10, 1, 300), row(0, 4, 0, 100), row(2, 20, 2, 320), row(1, 5, 0, 120, 'Home')]);

    expect(series.labels).toEqual(['0', '2']);
    expect(series.rps).toEqual([4, 20]);
    expect(series.p95).toEqual([100, 320]);
    expect(series.errorPercent).toEqual([0, 10]);
  });

  it('copes with no rows', () => {
    expect(toSeries([]).labels).toEqual([]);
  });
});
