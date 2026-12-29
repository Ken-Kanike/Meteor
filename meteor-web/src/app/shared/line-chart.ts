import { AfterViewInit, Component, ElementRef, OnDestroy, effect, inject, input, viewChild } from '@angular/core';
import { ThemeService } from '../core/theme.service';
import {
  CategoryScale,
  Chart,
  Legend,
  LineController,
  LineElement,
  LinearScale,
  PointElement,
  Filler,
  Tooltip,
} from 'chart.js';

Chart.register(LineController, LineElement, PointElement, LinearScale, CategoryScale, Filler, Tooltip, Legend);

/** One line on a chart. */
export interface Series {
  label: string;
  values: number[];
  /** A theme colour token, such as --chart-1. */
  color: string;
  /** Shade the area under the line. */
  fill?: boolean;
}

/** A small Chart.js line chart that redraws when its data changes. */
@Component({
  selector: 'app-line-chart',
  template: `<div class="wrap"><canvas #canvas [attr.aria-label]="title()" role="img"></canvas></div>`,
  styles: `.wrap { position: relative; height: 17rem; }`,
})
export class LineChart implements AfterViewInit, OnDestroy {
  readonly title = input.required<string>();
  readonly labels = input.required<string[]>();
  readonly series = input.required<Series[]>();
  readonly unit = input('');

  private readonly canvas = viewChild.required<ElementRef<HTMLCanvasElement>>('canvas');
  private readonly theme = inject(ThemeService);
  private chart?: Chart;

  constructor() {
    effect(() => {
      this.theme.theme();
      if (this.chart) {
        this.chart.options = this.options();
        this.chart.data.datasets = this.series().map((s) => this.dataset(s));
        this.chart.update('none');
      }
    });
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
    this.chart = new Chart(this.canvas().nativeElement, {
      type: 'line',
      data: { labels: this.labels(), datasets: this.series().map((s) => this.dataset(s)) },
      options: this.options(),
    });
  }

  /** Axis and text colours come from the page's theme tokens, so the chart follows light and dark mode. */
  private options() {
    const css = getComputedStyle(document.documentElement);
    const muted = css.getPropertyValue('--muted').trim() || '#888';
    const grid = css.getPropertyValue('--border').trim() || '#ddd';
    const font = { family: css.getPropertyValue('--font').trim() || 'sans-serif', size: 12 };
    const unit = this.unit();
    return {
      animation: false as const,
      maintainAspectRatio: false,
      interaction: { mode: 'index' as const, intersect: false },
      scales: {
        x: {
          title: { display: true, text: 'seconds', color: muted, font },
          ticks: { color: muted, font, maxTicksLimit: 8 },
          grid: { display: false },
          border: { color: grid },
        },
        y: {
          beginAtZero: true,
          title: { display: !!unit, text: unit, color: muted, font },
          ticks: { color: muted, font },
          grid: { color: grid },
          border: { display: false },
        },
      },
      plugins: {
        legend: { position: 'bottom' as const, labels: { color: muted, font, boxWidth: 10, boxHeight: 10, usePointStyle: true } },
        tooltip: { titleFont: font, bodyFont: font, padding: 10, cornerRadius: 8 },
      },
    };
  }

  ngOnDestroy(): void {
    this.chart?.destroy();
  }

  private dataset(s: Series) {
    const color = getComputedStyle(document.documentElement).getPropertyValue(s.color).trim() || '#7f8fff';
    return {
      label: s.label,
      data: s.values,
      borderColor: color,
      backgroundColor: color + '22',
      fill: s.fill ?? false,
      pointRadius: 0,
      borderWidth: 2,
      tension: 0.3,
    };
  }
}
