import { AfterViewInit, Component, ElementRef, OnDestroy, effect, input, viewChild } from '@angular/core';
import {
  CategoryScale,
  Chart,
  Legend,
  LineController,
  LineElement,
  LinearScale,
  PointElement,
  Tooltip,
} from 'chart.js';

Chart.register(LineController, LineElement, PointElement, LinearScale, CategoryScale, Tooltip, Legend);

/** One line on a chart. */
export interface Series {
  label: string;
  values: number[];
  color: string;
}

/** A small Chart.js line chart that redraws when its data changes. */
@Component({
  selector: 'app-line-chart',
  template: `<div class="wrap"><canvas #canvas [attr.aria-label]="title()" role="img"></canvas></div>`,
  styles: `.wrap { position: relative; height: 16rem; }`,
})
export class LineChart implements AfterViewInit, OnDestroy {
  readonly title = input.required<string>();
  readonly labels = input.required<string[]>();
  readonly series = input.required<Series[]>();
  readonly unit = input('');

  private readonly canvas = viewChild.required<ElementRef<HTMLCanvasElement>>('canvas');
  private chart?: Chart;

  constructor() {
    effect(() => {
      const labels = this.labels();
      const series = this.series();
      if (!this.chart) {
        return;
      }
      this.chart.data.labels = labels;
      this.chart.data.datasets = series.map((s) => this.dataset(s));
      this.chart.update('none');
    });
  }

  ngAfterViewInit(): void {
    const unit = this.unit();
    this.chart = new Chart(this.canvas().nativeElement, {
      type: 'line',
      data: { labels: this.labels(), datasets: this.series().map((s) => this.dataset(s)) },
      options: {
        animation: false,
        maintainAspectRatio: false,
        interaction: { mode: 'index', intersect: false },
        scales: {
          x: { title: { display: true, text: 'seconds' } },
          y: { beginAtZero: true, title: { display: !!unit, text: unit } },
        },
        plugins: { legend: { position: 'bottom' } },
      },
    });
  }

  ngOnDestroy(): void {
    this.chart?.destroy();
  }

  private dataset(s: Series) {
    return { label: s.label, data: s.values, borderColor: s.color, backgroundColor: s.color, pointRadius: 0, borderWidth: 2, tension: 0.2 };
  }
}
